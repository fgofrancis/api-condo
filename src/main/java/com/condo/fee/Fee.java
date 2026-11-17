package com.condo.fee;

import com.condo.apartment.Apartment;
import com.condo.common.ApiException;
import com.condo.common.TenantEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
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
        refreshStatus();
    }

    public void cancel() {
        if (paidAmount.signum() > 0) throw ApiException.business("No se puede anular una cuota con pagos aplicados. Anula primero el pago.");
        status = FeeStatus.CANCELLED;
    }

    private void refreshStatus() {
        if (status == FeeStatus.CANCELLED) return;
        status = paidAmount.compareTo(amount) >= 0 ? FeeStatus.PAID : paidAmount.signum() > 0 ? FeeStatus.PARTIAL : FeeStatus.PENDING;
    }
}
