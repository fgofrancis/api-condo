package com.condo.fee;

import com.condo.apartment.Apartment;
import com.condo.common.ApiException;
import com.condo.common.TenantEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import lombok.Getter;
import lombok.Setter;


@Entity @Table(name = "fees") @Getter @Setter
public class Fee extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "apartment_id") private Apartment apartment;
    @Column(nullable = false, length = 7) private String period;          // AAAA-MM
    @Column(nullable = false) private String concept;
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal amount;
    @Column(name = "paid_amount", nullable = false, precision = 14, scale = 2) private BigDecimal paidAmount = BigDecimal.ZERO;
    @Column(name = "due_date", nullable = false) private LocalDate dueDate;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private FeeStatus status = FeeStatus.PENDING;

    @Enumerated(EnumType.STRING) @Column(nullable = false) private FeeKind kind = FeeKind.REGULAR;
    /** Para recargos: cuota vencida que lo originó. */
    @Column(name = "source_fee_id") private UUID sourceFeeId;
    @Column(name = "waive_reason") private String waiveReason;
    @Column(name = "waived_by") private String waivedBy;
    @Column(name = "waived_at") private Instant waivedAt;
    /** Para cuotas extraordinarias: el aporte (Levy) que las originó. */
    @Column(name = "levy_id") private UUID levyId;
    /** Si esta cuota puede generar recargo por mora (REGULAR: sí; EXTRA: según el aporte; OPENING/LATE_FEE: no). */
    @Column(name = "late_fee_applies", nullable = false) private boolean lateFeeApplies = true;

    public BigDecimal remaining() { return amount.subtract(paidAmount); }

    public void applyPayment(BigDecimal value) {
        if (status == FeeStatus.CANCELLED || value.compareTo(remaining()) > 0)
            throw ApiException.business("Abono inválido para la cuota " + period);
        paidAmount = paidAmount.add(value);
        refreshStatus();
    }

    public void reversePayment(BigDecimal value) {
        if (value.compareTo(paidAmount) > 0) throw ApiException.business("Reverso inconsistente en la cuota " + period);
        paidAmount = paidAmount.subtract(value);
        if (waivedAt != null) {   // recargo condonado: lo condonado no vuelve a deberse al anular un pago
            if (paidAmount.signum() == 0) status = FeeStatus.CANCELLED;
            else { amount = paidAmount; status = FeeStatus.PAID; }
            return;
        }
        refreshStatus();
    }

    public void cancel() {
        if (paidAmount.signum() > 0) throw ApiException.business("No se puede anular una cuota con pagos aplicados. Anula primero el pago.");
        status = FeeStatus.CANCELLED;
    }

    /** Condonar un recargo: sin pagos queda anulado; con pagos parciales se rebaja al monto ya pagado. */
    public void waive(String reason, String by, Instant at) {
        if (kind != FeeKind.LATE_FEE) throw ApiException.business("Solo se pueden condonar recargos por mora");
        if (status == FeeStatus.CANCELLED || status == FeeStatus.PAID) throw ApiException.business("El recargo ya está saldado o condonado");
        waiveReason = reason; waivedBy = by; waivedAt = at;
        if (paidAmount.signum() == 0) status = FeeStatus.CANCELLED;
        else { amount = paidAmount; status = FeeStatus.PAID; }
    }

    private void refreshStatus() {
        if (status == FeeStatus.CANCELLED) return;
        status = paidAmount.compareTo(amount) >= 0 ? FeeStatus.PAID : paidAmount.signum() > 0 ? FeeStatus.PARTIAL : FeeStatus.PENDING;
    }
}