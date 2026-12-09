package com.condo.platform;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.common.ApiException;
import com.condo.common.CurrentUser;
import com.condo.common.TenantScope;
import com.condo.fee.Fee;
import com.condo.fee.FeeRepository;
import com.condo.owner.Owner;
import com.condo.owner.OwnerRepository;
import com.condo.platform.ExcelImportPlanner.AptRow;
import com.condo.platform.ExcelImportPlanner.FeeRow;
import com.condo.platform.ExcelImportPlanner.Plan;
import com.condo.platform.ImportDtos.Report;
import com.condo.platform.ImportDtos.Result;
import com.condo.tenant.TenantRepository;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;


/**
 * Carga inicial de un condominio desde Excel, en dos pasos: validar (sin escribir) e importar (todo o nada).
 * El servidor SIEMPRE vuelve a validar al importar: nunca confía en una validación previa del cliente.
 * Sin @Transactional de clase: la transacción se abre con TransactionTemplate DENTRO de TenantScope, para que
 * Hibernate abra su sesión ya con el tenant correcto.
 */
@Service
public class TenantImportService {
    private static final Logger log = LoggerFactory.getLogger(TenantImportService.class);
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private final TenantRepository tenants;
    private final OwnerRepository owners;
    private final ApartmentRepository apartments;
    private final FeeRepository fees;
    private final ExcelImportPlanner planner;
    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;

    public TenantImportService(TenantRepository tenants, OwnerRepository owners, ApartmentRepository apartments, FeeRepository fees,
                               ExcelImportPlanner planner, NamedParameterJdbcTemplate jdbc, PlatformTransactionManager tm, Clock clock) {
        this.tenants = tenants; this.owners = owners; this.apartments = apartments; this.fees = fees;
        this.planner = planner; this.jdbc = jdbc; this.tx = new TransactionTemplate(tm); this.clock = clock;
    }

    public Report validate(UUID tenantId, MultipartFile file, LocalDate cutoff) {
        precheck(tenantId, file, cutoff);
        Plan p = parse(file, cutoff);
        BigDecimal billing = p.apartments.stream().map(AptRow::feeAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal balance = p.apartments.stream().map(AptRow::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Report(p.errors == 0, p.owners.size(), p.apartments.size(), p.fees.size(), billing, balance,
                p.errors, p.warnings, p.truncated, p.issues);
    }

    public Result execute(UUID tenantId, MultipartFile file, LocalDate cutoff) {
        precheck(tenantId, file, cutoff);
        Plan p = parse(file, cutoff);
        if (p.errors > 0) throw ApiException.business("El archivo tiene " + p.errors + " error(es). Valida y corrígelos antes de importar.");

        Result result = TenantScope.run(tenantId, () -> tx.execute(status -> {
            tenants.lockById(tenantId).orElseThrow(() -> ApiException.notFound("Condominio"));   // serializa importaciones simultáneas
            ensureEmpty(tenantId);

            Map<String, Owner> ownerEntities = new LinkedHashMap<>();
            p.owners.forEach((k, o) -> {
                Owner e = new Owner();
                e.setFullName(o.name()); e.setDocumentId(o.doc()); e.setEmail(o.email()); e.setPhone(o.phone());
                ownerEntities.put(k, e);
            });
            owners.saveAll(ownerEntities.values());

            Map<String, Apartment> aptEntities = new LinkedHashMap<>();
            BigDecimal total = BigDecimal.ZERO;
            for (AptRow a : p.apartments) {
                Apartment e = new Apartment();
                e.setCode(a.code()); e.setDescription(a.description());
                e.setOwner(ownerEntities.get(ExcelImportPlanner.key(a.ownerDoc())));
                e.setFeeAmount(a.feeAmount()); e.setBalance(a.balance());
                aptEntities.put(ExcelImportPlanner.key(a.code()), e);
                total = total.add(a.balance());
            }
            apartments.saveAll(aptEntities.values());

            List<Fee> feeEntities = new ArrayList<>();
            for (FeeRow f : p.fees) {
                Fee e = new Fee();
                e.setApartment(aptEntities.get(ExcelImportPlanner.key(f.code())));
                e.setPeriod(f.period()); e.setConcept(f.concept()); e.setAmount(f.amount()); e.setDueDate(f.due());
                if (ExcelImportPlanner.INITIAL_CONCEPT.equals(f.concept())) { e.setKind(com.condo.fee.FeeKind.OPENING); e.setLateFeeApplies(false); }   // sin mora retroactiva
                feeEntities.add(e);   // paidAmount = 0 y status = PENDING por defecto
            }
            fees.saveAll(feeEntities);
            return new Result(ownerEntities.size(), aptEntities.size(), feeEntities.size(), total);
        }));
        log.info("Importación en condominio {} por {}: {} propietarios, {} apartamentos, {} cuotas, saldo {}",
                tenantId, CurrentUser.emailOrSystem(), result.owners(), result.apartments(), result.fees(), result.totalBalance());
        return result;
    }

    // ---------------- helpers ----------------
    private void precheck(UUID tenantId, MultipartFile file, LocalDate cutoff) {
        tenants.findById(tenantId).orElseThrow(() -> ApiException.notFound("Condominio"));
        if (cutoff == null) throw ApiException.business("Indica la fecha de corte de los saldos");
        if (cutoff.isAfter(LocalDate.now(clock))) throw ApiException.business("La fecha de corte no puede ser futura");
        if (file == null || file.isEmpty()) throw ApiException.business("Adjunta el archivo Excel");
        if (file.getSize() > MAX_BYTES) throw ApiException.business("El archivo excede el tamaño máximo (5 MB)");
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".xlsx")) throw ApiException.business("El archivo debe ser .xlsx (Excel moderno)");
        try (InputStream in = file.getInputStream()) {
            byte[] magic = in.readNBytes(4);   // un .xlsx es un ZIP: empieza por "PK\3\4"
            if (magic.length < 4 || magic[0] != 'P' || magic[1] != 'K' || magic[2] != 3 || magic[3] != 4)
                throw ApiException.business("El archivo no es un Excel .xlsx válido");
        } catch (IOException e) { throw ApiException.business("No se pudo leer el archivo"); }
        ensureEmpty(tenantId);
    }

    private Plan parse(MultipartFile file, LocalDate cutoff) {
        try (InputStream in = file.getInputStream()) { return planner.plan(in, cutoff); }
        catch (IOException e) { throw ApiException.business("No se pudo leer el archivo"); }
    }

    /** Carga inicial únicamente: evita duplicar propietarios, apartamentos o saldos. SQL explícito por tenant_id. */
    private void ensureEmpty(UUID tenantId) {
        Long n = jdbc.queryForObject("""
                select (select count(*) from owners where tenant_id = :t)
                     + (select count(*) from apartments where tenant_id = :t)
                     + (select count(*) from fees where tenant_id = :t)
                """, Map.of("t", tenantId), Long.class);
        if (n != null && n > 0)
            throw ApiException.conflict("Este condominio ya tiene datos. La importación solo está disponible para la carga inicial.");
    }
}