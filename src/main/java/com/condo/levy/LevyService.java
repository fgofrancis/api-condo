package com.condo.levy;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.common.ApiException;
import com.condo.common.CurrentUser;
import com.condo.fee.Fee;
import com.condo.fee.FeeKind;
import com.condo.fee.FeeRepository;
import com.condo.fee.FeeService;
import com.condo.levy.LevyDtos.*;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cuotas extraordinarias (aportes). Reglas:
 *  - Crear un aporte genera YA todas sus cuotas (una por apartamento y por mensualidad). Son cuotas normales (FeeKind.EXTRA):
 *    entran al saldo, se pagan FIFO, consumen saldo a favor, aparecen en el estado de cuenta y (si se indica) generan mora.
 *  - El reparto se calcula en centavos con BigInteger: la suma de las partes es EXACTAMENTE el total (el resto se distribuye
 *    por centavos, sin pérdidas ni sobrantes).
 *  - Un aporte solo se puede anular si ninguna de sus cuotas tiene pagos aplicados.
 */
@Service
public class LevyService {
    private static final int MAX_APARTMENTS = 2000, PREVIEW_LIMIT = 200;
    private final LevyRepository levies;
    private final FeeRepository fees;
    private final ApartmentRepository apartments;
    private final FeeService feeService;
    private final Clock clock;

    public LevyService(LevyRepository levies, FeeRepository fees, ApartmentRepository apartments, FeeService feeService, Clock clock) {
        this.levies = levies; this.fees = fees; this.apartments = apartments; this.feeService = feeService; this.clock = clock;
    }

    private record Share(Apartment apartment, BigInteger cents) {}

    // ---------------- Consultas ----------------
    @Transactional(readOnly = true)
    public Page<Summary> list(Pageable pageable) {
        Page<Levy> page = levies.findAll(pageable);
        Map<UUID, BigDecimal[]> totals = totals(page.getContent().stream().map(Levy::getId).toList());
        return page.map(l -> summary(l, totals.get(l.getId())));
    }

    @Transactional(readOnly = true)
    public Detail get(UUID id) { return detail(load(id)); }

    // ---------------- Vista previa ----------------
    @Transactional(readOnly = true)
    public Preview preview(CreateRequest r) {
        List<Share> shares = plan(r);
        BigInteger total = shares.stream().map(Share::cents).reduce(BigInteger.ZERO, BigInteger::add);
        BigInteger min = shares.stream().map(Share::cents).min(Comparator.naturalOrder()).orElse(BigInteger.ZERO);
        BigInteger max = shares.stream().map(Share::cents).max(Comparator.naturalOrder()).orElse(BigInteger.ZERO);
        List<PreviewRow> rows = shares.stream().limit(PREVIEW_LIMIT).map(s -> new PreviewRow(
                s.apartment().getId(), s.apartment().getCode(), s.apartment().getOwner().getFullName(),
                money(s.cents()), split(s.cents(), r.installments()).get(0))).toList();
        return new Preview(shares.size(), r.installments(), money(total), r.firstDueDate(),
                r.firstDueDate().plusMonths(r.installments() - 1L), money(min), money(max), shares.size() > PREVIEW_LIMIT, rows);
    }

    // ---------------- Crear ----------------
    @Transactional
    public Detail create(CreateRequest r) {
        String name = r.name().trim();
        if (levies.existsByNameIgnoreCase(name)) throw ApiException.conflict("Ya existe una cuota extraordinaria con ese nombre");
        List<Share> shares = plan(r);
        BigInteger total = shares.stream().map(Share::cents).reduce(BigInteger.ZERO, BigInteger::add);

        Levy l = new Levy();
        l.setName(name); l.setDescription(blank(r.description())); l.setApprovalReference(blank(r.approvalReference()));
        l.setDistribution(r.distribution()); l.setAmount(r.amount()); l.setInstallments(r.installments());
        l.setFirstDueDate(r.firstDueDate()); l.setApplyLateFee(r.applyLateFee());
        l.setApartmentsCount(shares.size()); l.setTotalAmount(money(total));
        levies.saveAndFlush(l);   // flush: fees.levy_id es una FK simple (sin asociación mapeada), el aporte debe existir antes

        int n = r.installments();
        for (Share s : shares) {
            Apartment a = apartments.lockById(s.apartment().getId()).orElseThrow();
            List<BigDecimal> parts = split(s.cents(), n);
            for (int k = 0; k < n; k++) {
                LocalDate due = r.firstDueDate().plusMonths(k);
                Fee f = new Fee();
                f.setApartment(a); f.setKind(FeeKind.EXTRA); f.setLevyId(l.getId()); f.setLateFeeApplies(r.applyLateFee());
                f.setPeriod(YearMonth.from(due).toString()); f.setConcept(concept(name, k, n));
                f.setAmount(parts.get(k)); f.setDueDate(due);
                fees.save(f);
            }
            feeService.afterFeesCreated(a);   // aplica saldo a favor si lo hay y recalcula el saldo
        }
        return detail(l);
    }

    // ---------------- Anular ----------------
    @Transactional
    public Detail cancel(UUID id, String reason) {
        Levy l = load(id);
        if (l.getStatus() == LevyStatus.CANCELLED) throw ApiException.business("La cuota extraordinaria ya está anulada");
        long paid = fees.countPaidByLevy(id);
        if (paid > 0) throw ApiException.business("No se puede anular: " + paid + " cuota(s) ya tienen pagos aplicados. Anula primero esos pagos.");
        Map<UUID, List<Fee>> byApartment = new LinkedHashMap<>();
        for (Fee f : fees.findActiveByLevy(id)) byApartment.computeIfAbsent(f.getApartment().getId(), k -> new ArrayList<>()).add(f);
        for (var e : byApartment.entrySet()) {
            Apartment a = apartments.lockById(e.getKey()).orElseThrow();
            e.getValue().forEach(Fee::cancel);
            feeService.refreshBalance(a);
        }
        l.cancel(reason.trim(), CurrentUser.emailOrSystem(), Instant.now(clock));
        return detail(l);
    }

    // ---------------- Cálculo del reparto (en centavos) ----------------
    private List<Share> plan(CreateRequest r) {
        List<Apartment> targets;
        if (r.apartmentIds() == null || r.apartmentIds().isEmpty()) targets = apartments.findActiveWithOwner();
        else {
            Set<UUID> ids = new LinkedHashSet<>(r.apartmentIds());
            targets = apartments.findByIdsWithOwner(ids);
            if (targets.size() != ids.size()) throw ApiException.business("Alguno de los apartamentos seleccionados no existe");
            if (targets.stream().anyMatch(a -> !a.isActive())) throw ApiException.business("Hay apartamentos inactivos en la selección");
        }
        if (targets.isEmpty()) throw ApiException.business("No hay apartamentos a los que cobrar");
        if (targets.size() > MAX_APARTMENTS) throw ApiException.business("Máximo " + MAX_APARTMENTS + " apartamentos por cuota extraordinaria");

        BigInteger amount = cents(r.amount());
        List<BigInteger> parts = switch (r.distribution()) {
            case FIXED_PER_APARTMENT -> targets.stream().map(a -> amount).toList();
            case EQUAL_SPLIT -> equalSplit(amount, targets.size());
            case PROPORTIONAL_TO_FEE -> proportional(amount, targets);
        };
        BigInteger n = BigInteger.valueOf(r.installments());
        List<Share> shares = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++) {
            if (parts.get(i).compareTo(n) < 0)
                throw ApiException.business("La parte de " + targets.get(i).getCode() + " es demasiado pequeña para " + r.installments() + " cuota(s)");
            shares.add(new Share(targets.get(i), parts.get(i)));
        }
        return shares;
    }

    private static List<BigInteger> equalSplit(BigInteger total, int n) {
        BigInteger[] qr = total.divideAndRemainder(BigInteger.valueOf(n));
        List<BigInteger> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(qr[0].add(i < qr[1].intValue() ? BigInteger.ONE : BigInteger.ZERO));
        return out;
    }

    /** Reparto proporcional a la cuota mensual, por el método del mayor resto: la suma es exactamente el total. */
    private static List<BigInteger> proportional(BigInteger total, List<Apartment> targets) {
        BigInteger weightSum = BigInteger.ZERO;
        List<BigInteger> weights = new ArrayList<>();
        for (Apartment a : targets) {
            BigInteger w = cents(a.getFeeAmount());
            if (w.signum() <= 0) throw ApiException.business("El apartamento " + a.getCode() + " tiene cuota mensual 0: no se puede prorratear por cuota");
            weights.add(w); weightSum = weightSum.add(w);
        }
        List<BigInteger> floors = new ArrayList<>(), rems = new ArrayList<>();
        BigInteger assigned = BigInteger.ZERO;
        for (BigInteger w : weights) {
            BigInteger[] qr = total.multiply(w).divideAndRemainder(weightSum);
            floors.add(qr[0]); rems.add(qr[1]); assigned = assigned.add(qr[0]);
        }
        int left = total.subtract(assigned).intValueExact();   // siempre < número de apartamentos
        Integer[] order = new Integer[targets.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, (x, y) -> { int c = rems.get(y).compareTo(rems.get(x)); return c != 0 ? c : Integer.compare(x, y); });
        for (int k = 0; k < left; k++) floors.set(order[k], floors.get(order[k]).add(BigInteger.ONE));
        return floors;
    }

    /** Divide en n mensualidades; los centavos sobrantes van a las primeras. */
    static List<BigDecimal> split(BigInteger cents, int n) {
        BigInteger[] qr = cents.divideAndRemainder(BigInteger.valueOf(n));
        List<BigDecimal> out = new ArrayList<>();
        for (int k = 0; k < n; k++) out.add(money(qr[0].add(k < qr[1].intValue() ? BigInteger.ONE : BigInteger.ZERO)));
        return out;
    }

    private static BigInteger cents(BigDecimal v) { return v.setScale(2, RoundingMode.HALF_UP).unscaledValue(); }
    private static BigDecimal money(BigInteger cents) { return new BigDecimal(cents, 2); }
    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    /** Concepto determinista (≤120): "Nombre" o "Nombre (2/6)". */
    private static String concept(String name, int k, int n) { return n == 1 ? name : name + " (" + (k + 1) + "/" + n + ")"; }

    // ---------------- Mapeo ----------------
    private Levy load(UUID id) { return levies.findOneById(id).orElseThrow(() -> ApiException.notFound("Cuota extraordinaria")); }

    private Map<UUID, BigDecimal[]> totals(Collection<UUID> ids) {
        Map<UUID, BigDecimal[]> out = new HashMap<>();
        if (ids.isEmpty()) return out;
        for (Object[] row : fees.levyTotals(ids)) out.put((UUID) row[0], new BigDecimal[]{(BigDecimal) row[1], (BigDecimal) row[2]});
        return out;
    }

    private Summary summary(Levy l, BigDecimal[] t) {
        BigDecimal billed = t == null ? BigDecimal.ZERO : t[0], paid = t == null ? BigDecimal.ZERO : t[1];
        return new Summary(l.getId(), l.getName(), l.getDescription(), l.getApprovalReference(), l.getDistribution(), l.getAmount(),
                l.getInstallments(), l.getFirstDueDate(), l.isApplyLateFee(), l.getApartmentsCount(), l.getTotalAmount(),
                billed, paid, billed.subtract(paid), l.getStatus(), l.getCreatedAt(), l.getCreatedBy(),
                l.getCancelledAt(), l.getCancelledBy(), l.getCancelReason());
    }

    private Detail detail(Levy l) {
        Map<UUID, BigDecimal[]> t = totals(List.of(l.getId()));
        List<ApartmentRow> rows = new ArrayList<>();
        for (Object[] r : fees.levyByApartment(l.getId())) {
            BigDecimal assigned = (BigDecimal) r[3], paid = (BigDecimal) r[4];
            rows.add(new ApartmentRow((UUID) r[0], (String) r[1], (String) r[2], assigned, paid, assigned.subtract(paid)));
        }
        return new Detail(summary(l, t.get(l.getId())), rows);
    }
}
