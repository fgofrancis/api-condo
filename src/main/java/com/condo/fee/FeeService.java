package com.condo.fee;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.common.ApiException;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FeeService {
    static final String DEFAULT_CONCEPT = "Cuota de mantenimiento";
    private final FeeRepository fees;
    private final ApartmentRepository apartments;
    private final Clock clock;

    public FeeService(FeeRepository fees, ApartmentRepository apartments, Clock clock) {
        this.fees = fees; this.apartments = apartments; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<FeeDtos.Response> list(String period, UUID apartmentId, FeeStatus status, boolean overdueOnly, Pageable pageable) {
        LocalDate today = LocalDate.now(clock);
        Specification<Fee> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (period != null && !period.isBlank()) ps.add(cb.equal(root.get("period"), period));
            if (apartmentId != null) ps.add(cb.equal(root.get("apartment").get("id"), apartmentId));
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            if (overdueOnly) {
                ps.add(root.get("status").in(FeeStatus.PENDING, FeeStatus.PARTIAL));
                ps.add(cb.lessThan(root.get("dueDate"), today));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return fees.findAll(spec, pageable).map(f -> FeeDtos.Response.of(f, today));
    }

    /** Genera la cuota del periodo para cada apartamento activo, usando el monto de cuota de cada uno. Idempotente. */
    @Transactional
    public FeeDtos.GenerateResult generate(FeeDtos.GenerateRequest r) {
        String concept = r.concept() == null || r.concept().isBlank() ? DEFAULT_CONCEPT : r.concept().trim();
        Set<UUID> already = new HashSet<>(fees.apartmentIdsWithFee(r.period(), concept));
        int created = 0, skipped = 0;
        for (Apartment a : apartments.findBillable()) {
            if (already.contains(a.getId())) { skipped++; continue; }
            fees.save(newFee(a, r.period(), concept, a.getFeeAmount(), r.dueDate()));
            refreshBalance(a);
            created++;
        }
        return new FeeDtos.GenerateResult(created, skipped);
    }

    @Transactional
    public FeeDtos.Response create(FeeDtos.CreateRequest r) {
        Apartment a = apartments.lockById(r.apartmentId()).orElseThrow(() -> ApiException.notFound("Apartamento"));
        if (fees.existsByApartmentIdAndPeriodAndConceptIgnoreCase(a.getId(), r.period(), r.concept().trim()))
            throw ApiException.conflict("Ya existe esa cuota para el apartamento y periodo");
        Fee f = fees.save(newFee(a, r.period(), r.concept().trim(), r.amount(), r.dueDate()));
        refreshBalance(a);
        return FeeDtos.Response.of(f, LocalDate.now(clock));
    }

    @Transactional
    public void cancel(UUID id) {
        Fee f = fees.findOneById(id).orElseThrow(() -> ApiException.notFound("Cuota"));
        Apartment a = apartments.lockById(f.getApartment().getId()).orElseThrow();
        f.cancel();
        refreshBalance(a);
    }

    /** Recalcula el saldo desde las cuotas (no incrementa), para que nunca se desfase. */
    public void refreshBalance(Apartment a) {
        fees.flush();
        a.setBalance(fees.pendingTotal(a.getId()));
    }

    private Fee newFee(Apartment a, String period, String concept, java.math.BigDecimal amount, LocalDate due) {
        Fee f = new Fee();
        f.setApartment(a); f.setPeriod(period); f.setConcept(concept); f.setAmount(amount); f.setDueDate(due);
        return f;
    }
}
