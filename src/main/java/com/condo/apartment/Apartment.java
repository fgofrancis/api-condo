package com.condo.apartment;

import com.condo.common.TenantEntity;
import com.condo.owner.Owner;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "apartments") @Getter @Setter
public class Apartment extends TenantEntity {
    @Column(nullable = false) private String code;
    private String description;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "owner_id") private Owner owner;
    /** Monto de la cuota mensual de este apartamento. */
    @Column(name = "fee_amount", nullable = false, precision = 14, scale = 2) private BigDecimal feeAmount;
    /** Saldo adeudado = suma de lo pendiente de todas las cuotas vigentes. Lo mantiene FeeService.refreshBalance. */
    @Column(nullable = false, precision = 14, scale = 2) private BigDecimal balance = BigDecimal.ZERO;
    /** Saldo a favor (pagos adelantados aún sin aplicar). Lo mantiene CreditService. */
    @Column(name = "credit_balance", nullable = false, precision = 14, scale = 2) private BigDecimal creditBalance = BigDecimal.ZERO;
    private boolean active = true;
}
