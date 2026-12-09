package com.condo.latefee;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.common.ApiException;
import com.condo.fee.*;
import com.condo.latefee.LateFeeDtos.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mora y recargos. Reglas:
 *  - El recargo es una cuota más (FeeKind.LATE_FEE): el saldo sigue siendo la suma de las cuotas y el estado de cuenta lo muestra.
 *  - Interés SIMPLE: se calcula sobre lo pendiente de la cuota original; nunca sobre otros recargos.
 *  - Cada ejecución cobra solo el periodo indicado (sin retroactividad automática) y es idempotente por apartamento/periodo/cuota.
 *  - Una cuota está vencida si hoy > vencimiento + días de gracia. Los saldos iniciales importados (OPENING) no generan mora.
 */
@Service
public class LateFeeService {
    private static final int PREVIEW_LIMIT = 200;
    private final LateFeePolicyRepository policies;
    private final FeeRepository fees;
    private final ApartmentRepository apartments;
    private final FeeService feeService;
    private final Clock clock;

    public LateFeeService(LateFeePolicyRepository policies, FeeRepository fees, ApartmentRepository apartments,
                          FeeService feeService, Clock clock) {
        this.policies = policies; this.fees = fees; this.apartments = apartments;
        this.feeService = feeService; this.clock = clock;
    }

    // ---------------- Política ----------------
    @Transactional(readOnly = true)
    public PolicyResponse policy() {
        return policies.findFirstByOrderByCreatedAtAsc().map(LateFeeService::toResponse)
                .orElse(new PolicyResponse(false, LateFeeType.PERCENT, new BigDecimal("2.0000"), 5, null));
    }

    @Transactional
    public PolicyResponse savePolicy(PolicyRequest r) {
        if (r.type() == LateFeeType.PERCENT && r.value().compareTo(new BigDecimal("100")) > 0)
            throw ApiException.business("El porcentaje no puede superar 100");
        LateFeePolicy p = policies.findFirstByOrderByCreatedAtAsc().orElseGet(LateFeePolicy::new);
        p.setEnabled(r.enabled()); p.setType(r.type()); p.setValue(r.value());
        p.setGraceDays(r.graceDays()); p.setCapPercent(r.capPercent());
        return toResponse(policies.save(p));
    }

    private static PolicyResponse toResponse(LateFeePolicy p) {
        return new PolicyResponse(p.isEnabled(), p.getType(), p.getValue(), p.getGraceDays(), p.getCapPercent());
    }

    // ---------------- Cálculo / generación ----------------
    private record Planned(Fee source, BigDecimal amount) {}
    private record Plan(String period, LocalDate asOf, List<Planned> items) {}

    @Transactional(readOnly = true)
    public Preview preview(String period) {
        Plan plan = plan(period);
        BigDecimal total = plan.items().stream().map(Planned::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        long aptCount = plan.items().stream().map(i -> i.source().getApartment().getId()).distinct().count();
        List<Charge> items = plan.items().stream().limit(PREVIEW_LIMIT).map(i -> {
            Fee f = i.source();
            return new Charge(f.getId(), f.getApartment().getId(), f.getApartment().getCode(), f.getApartment().getOwner().getFullName(),
                    f.getConcept(), f.getPeriod(), f.getDueDate(), f.remaining(), i.amount());
        }).toList();
        return new Preview(plan.period(), plan.asOf(), plan.items().size(), (int) aptCount, total, plan.items().size() > PREVIEW_LIMIT, items);
    }

    @Transactional
    public GenerateResult generate(String period) {
        Plan plan = plan(period);
        Map<UUID, List<Planned>> byApartment = new LinkedHashMap<>();
        for (Planned p : plan.items()) byApartment.computeIfAbsent(p.source().getApartment().getId(), k -> new ArrayList<>()).add(p);

        int created = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (var entry : byApartment.entrySet()) {
            Apartment a = apartments.lockById(entry.getKey()).orElseThrow();
            for (Planned p : entry.getValue()) {
                Fee f = new Fee();
                f.setApartment(a); f.setKind(FeeKind.LATE_FEE); f.setLateFeeApplies(false); f.setSourceFeeId(p.source().getId());
                f.setPeriod(plan.period()); f.setConcept(concept(p.source()));
                f.setAmount(p.amount()); f.setDueDate(plan.asOf());
                fees.save(f);
                created++; total = total.add(p.amount());
            }
            feeService.afterFeesCreated(a);
        }
        return new GenerateResult(plan.period(), created, byApartment.size(), total);
    }

    private Plan plan(String periodParam) {
        LateFeePolicy pol = policies.findFirstByOrderByCreatedAtAsc().orElse(null);
        if (pol == null || !pol.isEnabled()) throw ApiException.business("La mora no está habilitada. Configura y activa la política primero.");

        YearMonth now = YearMonth.now(clock);
        YearMonth ym = periodParam == null || periodParam.isBlank() ? now : YearMonth.parse(periodParam);
        if (ym.isAfter(now)) throw ApiException.business("No se pueden generar recargos de un periodo futuro");
        LocalDate today = LocalDate.now(clock);
        LocalDate asOf = ym.atEndOfMonth().isAfter(today) ? today : ym.atEndOfMonth();
        LocalDate threshold = asOf.minusDays(pol.getGraceDays());   // vencida si vencimiento < threshold (vencimiento + gracia < asOf)
        String period = ym.toString();

        Set<String> existing = new HashSet<>();
        for (Object[] row : fees.lateKeys(period)) existing.add(row[0] + "|" + row[1]);
        Map<UUID, BigDecimal> charged = new HashMap<>();
        for (Object[] row : fees.lateTotals()) charged.put((UUID) row[0], (BigDecimal) row[1]);
        Set<UUID> everCharged = new HashSet<>(fees.lateSources());

        List<Planned> items = new ArrayList<>();
        for (Fee src : fees.findOverdueRegular(threshold)) {
            if (existing.contains(src.getApartment().getId() + "|" + concept(src))) continue;          // idempotencia
            if (pol.getType() == LateFeeType.FIXED && everCharged.contains(src.getId())) continue;     // fijo: una sola vez
            BigDecimal amount = pol.getType() == LateFeeType.PERCENT
                    ? src.remaining().multiply(pol.getValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                    : pol.getValue().setScale(2, RoundingMode.HALF_UP);
            if (pol.getCapPercent() != null) {
                BigDecimal cap = src.getAmount().multiply(pol.getCapPercent()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                amount = amount.min(cap.subtract(charged.getOrDefault(src.getId(), BigDecimal.ZERO)));
            }
            if (amount.signum() > 0) items.add(new Planned(src, amount));
        }
        return new Plan(period, asOf, items);
    }

    /** Concepto determinista (≤120 caracteres): sirve también como clave de idempotencia. */
    static String concept(Fee src) {
        String tail = " " + src.getPeriod();
        String base = "Recargo por mora " + src.getConcept();
        int max = 120 - tail.length();
        return (base.length() > max ? base.substring(0, max) : base) + tail;
    }
}