package com.condo.statement;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.common.ApiException;
import com.condo.fee.Fee;
import com.condo.fee.FeeRepository;
import com.condo.payment.Payment;
import com.condo.payment.PaymentRepository;
import com.condo.payment.PaymentStatus;
import com.condo.statement.StatementDtos.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
/**
 * Libro mayor del apartamento: cuota = débito (en su fecha de vencimiento), pago = crédito (en su fecha),
 * anulación = débito de reverso (en la fecha de anulación). Así el saldo corrido siempre cuadra con el
 * saldo del apartamento y la anulación queda visible en el estado de cuenta.
 * El saldo corrido puede quedar NEGATIVO: es el saldo a favor (pagos adelantados aún no aplicados).
 */
@Service
public class StatementService {
    private final ApartmentRepository apartments;
    private final FeeRepository fees;
    private final PaymentRepository payments;
    private final Clock clock;

    public StatementService(ApartmentRepository apartments, FeeRepository fees, PaymentRepository payments, Clock clock) {
        this.apartments = apartments; this.fees = fees; this.payments = payments; this.clock = clock;
    }

    private record Raw(LocalDate date, int order, Instant created, Type type, String description, String reference,
                       BigDecimal debit, BigDecimal credit) {}

    @Transactional(readOnly = true)
    public Statement build(UUID apartmentId, LocalDate from, LocalDate to) {
        Apartment a = apartments.findWithOwner(apartmentId).orElseThrow(() -> ApiException.notFound("Apartamento"));
        if (from != null && to != null && from.isAfter(to)) throw ApiException.business("La fecha inicial no puede ser posterior a la final");
        LocalDate today = LocalDate.now(clock);

        List<Raw> raws = new ArrayList<>();
        List<Fee> feeList = fees.findActiveByApartment(apartmentId);
        BigDecimal overdue = BigDecimal.ZERO;
        for (Fee f : feeList) {
            boolean late = f.getKind() == com.condo.fee.FeeKind.LATE_FEE;
            raws.add(new Raw(f.getDueDate(), 0, f.getCreatedAt(), late ? Type.LATE_FEE : f.getKind() == com.condo.fee.FeeKind.EXTRA ? Type.EXTRA : Type.FEE, late ? f.getConcept() : f.getConcept() + " " + f.getPeriod(), f.getPeriod(), f.getAmount(), BigDecimal.ZERO));
            if (f.getDueDate().isBefore(today)) overdue = overdue.add(f.remaining());
        }
        for (Payment p : payments.findByApartment(apartmentId)) {
            String detail = p.getMethod().name() + (p.getReference() == null ? "" : " · " + p.getReference());
            raws.add(new Raw(p.getPaymentDate(), 1, p.getCreatedAt(), Type.PAYMENT, "Pago " + p.receiptNumber() + " (" + detail + ")", p.receiptNumber(), BigDecimal.ZERO, p.getAmount()));
            if (p.getStatus() == PaymentStatus.CANCELLED) {
                LocalDate d = p.getCancelledAt().atZone(clock.getZone()).toLocalDate();
                raws.add(new Raw(d, 2, p.getCancelledAt(), Type.PAYMENT_VOID, "Anulación de " + p.receiptNumber() + ": " + p.getCancelReason(), p.receiptNumber(), p.getAmount(), BigDecimal.ZERO));
            }
        }
        raws.sort(Comparator.comparing(Raw::date).thenComparingInt(Raw::order).thenComparing(Raw::created));

        BigDecimal running = BigDecimal.ZERO, opening = BigDecimal.ZERO, debits = BigDecimal.ZERO, credits = BigDecimal.ZERO;
        List<Movement> out = new ArrayList<>();
        for (Raw r : raws) {
            running = running.add(r.debit()).subtract(r.credit());
            if (from != null && r.date().isBefore(from)) { opening = running; continue; }
            if (to != null && r.date().isAfter(to)) continue;
            debits = debits.add(r.debit()); credits = credits.add(r.credit());
            out.add(new Movement(r.date(), r.type(), r.description(), r.reference(), r.debit(), r.credit(), running));
        }
        BigDecimal closing = opening.add(debits).subtract(credits);
        var owner = a.getOwner();
        return new Statement(
                new ApartmentInfo(a.getId(), a.getCode(), a.getDescription(), a.getFeeAmount(), a.getBalance(), a.getCreditBalance()),
                new OwnerInfo(owner.getId(), owner.getFullName(), owner.getDocumentId(), owner.getEmail(), owner.getPhone()),
                from, to, Instant.now(clock), opening, debits, credits, closing, overdue, out);
    }
}