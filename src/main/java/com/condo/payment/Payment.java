package com.condo.payment;

import com.condo.apartment.Apartment;
import com.condo.common.ApiException;
import com.condo.common.TenantEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "payments") @Getter @Setter
public class Payment extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "apartment_id") private Apartment apartment;
    @Column(nullable = false) private long number;
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal amount;
    @Column(name = "payment_date", nullable = false) private LocalDate paymentDate;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private PaymentMethod method;
    private String reference;
    private String notes;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private PaymentStatus status = PaymentStatus.ACTIVE;
    @Column(name = "cancelled_at") private Instant cancelledAt;
    @Column(name = "cancelled_by") private String cancelledBy;
    @Column(name = "cancel_reason") private String cancelReason;

    /** Parte del pago que excedió las cuotas pendientes y quedó como saldo a favor. */
    @Column(name = "credit_amount", nullable = false, precision = 14, scale = 2) private BigDecimal creditAmount = BigDecimal.ZERO;
    /** Parte de ese saldo a favor que aún no se ha aplicado a cuotas nuevas. */
    @Column(name = "credit_remaining", nullable = false, precision = 14, scale = 2) private BigDecimal creditRemaining = BigDecimal.ZERO;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL)
    private List<PaymentAllocation> allocations = new ArrayList<>();

    public String receiptNumber() { return "REC-%06d".formatted(number); }

    /** El pago nunca se borra: se anula conservando quién, cuándo y por qué (trazabilidad contable). */
    public void cancel(String reason, String by, Instant at) {
        if (status == PaymentStatus.CANCELLED) throw ApiException.business("El pago ya está anulado");
        status = PaymentStatus.CANCELLED;
        cancelReason = reason; cancelledBy = by; cancelledAt = at;
        creditRemaining = BigDecimal.ZERO;   // un pago anulado ya no aporta saldo a favor
    }
}
