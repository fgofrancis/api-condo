package com.condo.payment;

import com.condo.common.TenantEntity;
import com.condo.fee.Fee;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "payment_allocations") @Getter @Setter
public class PaymentAllocation extends TenantEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "payment_id") private Payment payment;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "fee_id") private Fee fee;
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal amount;
}
