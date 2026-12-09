package com.condo.levy;

import com.condo.common.ApiException;
import com.condo.common.TenantEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

/** Aporte / cuota extraordinaria aprobada por el condominio. Al crearse genera una cuota (o varias) por apartamento. */
@Entity @Table(name = "levies") @Getter @Setter
public class Levy extends TenantEntity {
    @Column(nullable = false) private String name;
    private String description;
    @Column(name = "approval_reference") private String approvalReference;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private LevyDistribution distribution;
    /** Monto por apartamento (FIXED_PER_APARTMENT) o total a repartir (resto). */
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal amount;
    @Column(nullable = false) private int installments;
    @Column(name = "first_due_date", nullable = false) private LocalDate firstDueDate;
    @Column(name = "apply_late_fee", nullable = false) private boolean applyLateFee;
    @Column(name = "apartments_count", nullable = false) private int apartmentsCount;
    @Column(name = "total_amount", nullable = false, precision = 16, scale = 2) private BigDecimal totalAmount;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private LevyStatus status = LevyStatus.ACTIVE;
    @Column(name = "cancelled_at") private Instant cancelledAt;
    @Column(name = "cancelled_by") private String cancelledBy;
    @Column(name = "cancel_reason") private String cancelReason;

    public void cancel(String reason, String by, Instant at) {
        if (status == LevyStatus.CANCELLED) throw ApiException.business("La cuota extraordinaria ya está anulada");
        status = LevyStatus.CANCELLED; cancelReason = reason; cancelledBy = by; cancelledAt = at;
    }
}
