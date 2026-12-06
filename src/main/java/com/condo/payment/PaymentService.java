package com.condo.payment;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.common.ApiException;
import com.condo.common.CurrentUser;
import com.condo.common.TenantContext;
import com.condo.fee.Fee;
import com.condo.fee.FeeRepository;
import com.condo.fee.FeeService;
import com.condo.tenant.Tenant;
import com.condo.tenant.TenantRepository;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {
    private final PaymentRepository payments;
    private final ApartmentRepository apartments;
    private final FeeRepository fees;
    private final FeeService feeService;
    private final CreditService creditService;
    private final TenantRepository tenants;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, ApartmentRepository apartments, FeeRepository fees,
                          FeeService feeService, CreditService creditService, TenantRepository tenants, Clock clock) {
        this.payments = payments; this.apartments = apartments; this.fees = fees;
        this.feeService = feeService; this.creditService = creditService; this.tenants = tenants; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<PaymentDtos.Response> list(UUID apartmentId, PaymentStatus status, LocalDate from, LocalDate to, Pageable pageable) {
        Specification<Payment> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (apartmentId != null) ps.add(cb.equal(root.get("apartment").get("id"), apartmentId));
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            if (from != null) ps.add(cb.greaterThanOrEqualTo(root.get("paymentDate"), from));
            if (to != null) ps.add(cb.lessThanOrEqualTo(root.get("paymentDate"), to));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return payments.findAll(spec, pageable).map(PaymentDtos.Response::of);
    }

    @Transactional(readOnly = true)
    public PaymentDtos.Response get(UUID id) {
        return PaymentDtos.Response.of(payments.findOneById(id).orElseThrow(() -> ApiException.notFound("Pago")));
    }

    /** Registra un pago y lo aplica automáticamente a las cuotas más antiguas (FIFO). */
    @Transactional
    public PaymentDtos.Response register(PaymentDtos.RegisterRequest r) {
        if (r.paymentDate().isAfter(LocalDate.now(clock))) throw ApiException.business("La fecha del pago no puede ser futura");
        Apartment apt = apartments.lockById(r.apartmentId()).orElseThrow(() -> ApiException.notFound("Apartamento"));
        if (!apt.isActive()) throw ApiException.business("El apartamento está inactivo");

        List<Fee> payable = fees.findPayable(apt.getId());
        BigDecimal pending = payable.stream().map(Fee::remaining).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal excess = r.amount().subtract(pending).max(BigDecimal.ZERO);
        if (excess.signum() > 0 && !r.allowCredit())
            throw ApiException.business("El monto excede el saldo pendiente (" + pending.toPlainString() + "). Confirma que el excedente ("
                    + excess.toPlainString() + ") quedará como saldo a favor.");

        Tenant tenant = tenants.lockById(TenantContext.require()).orElseThrow();   // consecutivo de recibos sin huecos ni duplicados
        Payment p = new Payment();
        p.setApartment(apt);
        p.setNumber(tenant.getNextPaymentNumber());
        tenant.setNextPaymentNumber(p.getNumber() + 1);
        p.setAmount(r.amount()); p.setPaymentDate(r.paymentDate()); p.setMethod(r.method());
        p.setReference(blankToNull(r.reference())); p.setNotes(blankToNull(r.notes()));

        BigDecimal left = r.amount();
        for (Fee f : payable) {
            if (left.signum() == 0) break;
            BigDecimal applied = left.min(f.remaining());
            f.applyPayment(applied);
            PaymentAllocation al = new PaymentAllocation();
            al.setPayment(p); al.setFee(f); al.setAmount(applied);
            p.getAllocations().add(al);
            left = left.subtract(applied);
        }
        p.setCreditAmount(left);          // lo que no cubrió cuotas queda como saldo a favor
        p.setCreditRemaining(left);
        payments.save(p);
        feeService.refreshBalance(apt);
        creditService.refreshCredit(apt);
        return PaymentDtos.Response.of(p);
    }

    /** Anula el pago: revierte lo aplicado a cada cuota y recalcula el saldo. */
    @Transactional
    public PaymentDtos.Response cancel(UUID id, String reason) {
        Payment p = payments.findOneById(id).orElseThrow(() -> ApiException.notFound("Pago"));
        Apartment apt = apartments.lockById(p.getApartment().getId()).orElseThrow();
        p.cancel(reason.trim(), CurrentUser.emailOrSystem(), Instant.now(clock));
        for (PaymentAllocation al : p.getAllocations()) al.getFee().reversePayment(al.getAmount());   // incluye lo que consumió el crédito
        feeService.refreshBalance(apt);
        creditService.refreshCredit(apt);
        return PaymentDtos.Response.of(p);
    }

    /** Aplica manualmente el saldo a favor de un apartamento a sus cuotas pendientes (útil para regularizar casos previos). */
    @Transactional
    public PaymentDtos.CreditResult applyCredit(UUID apartmentId) {
        Apartment apt = apartments.lockById(apartmentId).orElseThrow(() -> ApiException.notFound("Apartamento"));
        BigDecimal applied = creditService.applyCredit(apt);
        return new PaymentDtos.CreditResult(applied, apt.getBalance(), apt.getCreditBalance());
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
}