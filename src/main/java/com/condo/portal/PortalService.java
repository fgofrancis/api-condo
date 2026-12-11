package com.condo.portal;

import com.condo.apartment.Apartment;
import com.condo.apartment.ApartmentRepository;
import com.condo.common.ApiException;
import com.condo.common.CurrentUser;
import com.condo.fee.Fee;
import com.condo.fee.FeeRepository;
import com.condo.fee.FeeStatus;
import com.condo.owner.Owner;
import com.condo.owner.OwnerRepository;
import com.condo.payment.Payment;
import com.condo.payment.PaymentRepository;
import com.condo.portal.PortalDtos.*;
import com.condo.statement.StatementDtos;
import com.condo.statement.StatementService;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Portal del propietario (solo lectura). El propietario se toma SIEMPRE del claim firmado "owner_id" del JWT,
 * nunca de un parámetro de la petición. Todo apartamento solicitado se verifica contra ese propietario; si no es suyo
 * se responde 404, igual que si no existiera, para no revelar qué ids existen.
 * Los DTO exponen solo lo necesario: nada de usuarios internos, notas, motivos de anulación ni condonaciones.
 */
@Service
public class PortalService {
    private final ApartmentRepository apartments;
    private final FeeRepository fees;
    private final PaymentRepository payments;
    private final OwnerRepository owners;
    private final StatementService statements;
    private final Clock clock;

    public PortalService(ApartmentRepository apartments, FeeRepository fees, PaymentRepository payments,
                         OwnerRepository owners, StatementService statements, Clock clock) {
        this.apartments = apartments; this.fees = fees; this.payments = payments;
        this.owners = owners; this.statements = statements; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Summary summary() {
        UUID ownerId = ownerId();
        Owner owner = owners.findOneById(ownerId).orElseThrow(() -> ApiException.notFound("Propietario"));
        LocalDate today = LocalDate.now(clock);
        List<ApartmentCard> cards = new ArrayList<>();
        BigDecimal balance = BigDecimal.ZERO, credit = BigDecimal.ZERO, overdue = BigDecimal.ZERO;
        for (Apartment a : apartments.findActiveByOwner(ownerId)) {
            BigDecimal od = BigDecimal.ZERO, nextAmount = BigDecimal.ZERO;
            LocalDate next = null;
            for (Fee f : fees.findActiveByApartment(a.getId())) {
                if (f.remaining().signum() <= 0) continue;
                if (f.getDueDate().isBefore(today)) od = od.add(f.remaining());
                else if (next == null || f.getDueDate().isBefore(next)) { next = f.getDueDate(); nextAmount = f.remaining(); }
                else if (f.getDueDate().isEqual(next)) nextAmount = nextAmount.add(f.remaining());
            }
            cards.add(new ApartmentCard(a.getId(), a.getCode(), a.getDescription(), a.getFeeAmount(), a.getBalance(),
                    a.getCreditBalance(), od, next, nextAmount));
            balance = balance.add(a.getBalance()); credit = credit.add(a.getCreditBalance()); overdue = overdue.add(od);
        }
        return new Summary(owner.getFullName(), CurrentUser.tenantName(), balance, credit, overdue, cards);
    }

    @Transactional(readOnly = true)
    public Page<FeeRow> fees(UUID apartmentId, FeeStatus status, Pageable pageable) {
        owned(apartmentId);
        LocalDate today = LocalDate.now(clock);
        Specification<Fee> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("apartment").get("id"), apartmentId));
            ps.add(cb.notEqual(root.get("status"), FeeStatus.CANCELLED));   // lo anulado o condonado no se muestra
            if (status != null) ps.add(cb.equal(root.get("status"), status));
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return fees.findAll(spec, pageable).map(f -> new FeeRow(f.getId(), f.getPeriod(), f.getConcept(), f.getKind(), f.getAmount(),
                f.getPaidAmount(), f.remaining(), f.getDueDate(), f.getStatus(),
                (f.getStatus() == FeeStatus.PENDING || f.getStatus() == FeeStatus.PARTIAL) && f.getDueDate().isBefore(today)));
    }

    @Transactional(readOnly = true)
    public Page<PaymentRow> payments(UUID apartmentId, Pageable pageable) {
        owned(apartmentId);
        Specification<Payment> spec = (root, q, cb) -> cb.equal(root.get("apartment").get("id"), apartmentId);
        return payments.findAll(spec, pageable).map(p -> new PaymentRow(p.getId(), p.receiptNumber(), p.getPaymentDate(), p.getMethod(),
                p.getReference(), p.getAmount(), p.getStatus(), p.getCreditAmount(),
                p.getAllocations().stream().map(a -> new AllocationRow(a.getFee().getPeriod(), a.getFee().getConcept(), a.getAmount())).toList()));
    }

    @Transactional(readOnly = true)
    public StatementDtos.Statement statement(UUID apartmentId, LocalDate from, LocalDate to) {
        owned(apartmentId);
        StatementDtos.Statement s = statements.build(apartmentId, from, to);
        // El motivo de una anulación es información interna: el propietario solo ve que se anuló.
        List<StatementDtos.Movement> movements = s.movements().stream().map(m -> m.type() == StatementDtos.Type.PAYMENT_VOID
                ? new StatementDtos.Movement(m.date(), m.type(), "Anulación de " + m.reference(), m.reference(), m.debit(), m.credit(), m.balance())
                : m).toList();
        return new StatementDtos.Statement(s.apartment(), s.owner(), s.from(), s.to(), s.generatedAt(), s.openingBalance(),
                s.totalDebits(), s.totalCredits(), s.closingBalance(), s.overdueAmount(), movements);
    }

    private UUID ownerId() {
        UUID id = CurrentUser.ownerId();
        if (id == null) throw new org.springframework.security.access.AccessDeniedException("Sin propietario asociado");
        return id;
    }

    private Apartment owned(UUID apartmentId) {
        UUID ownerId = ownerId();
        Apartment a = apartments.findWithOwner(apartmentId).orElseThrow(() -> ApiException.notFound("Apartamento"));
        if (!a.isActive() || !a.getOwner().getId().equals(ownerId)) throw ApiException.notFound("Apartamento");
        return a;
    }
}
