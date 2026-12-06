package com.condo.latefee;

import com.condo.common.TenantEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

/** Política de mora del condominio (una sola fila por tenant). */
@Entity @Table(name = "late_fee_policies") @Getter @Setter
public class LateFeePolicy extends TenantEntity {
    private boolean enabled;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private LateFeeType type = LateFeeType.PERCENT;
    @Column(nullable = false, precision = 12, scale = 4) private BigDecimal value = BigDecimal.ZERO;
    @Column(name = "grace_days", nullable = false) private int graceDays;
    /** Tope: el total de recargos de una cuota no supera este % del monto de la cuota. Null = sin tope. */
    @Column(name = "cap_percent", precision = 7, scale = 2) private BigDecimal capPercent;
}
