package com.condo.fee;

/**
 * REGULAR: cuota normal. LATE_FEE: recargo por mora. OPENING: saldo inicial importado (no genera mora retroactiva).
 * EXTRA: cuota extraordinaria (aporte) originada por un Levy.
 */
public enum FeeKind { REGULAR, LATE_FEE, OPENING, EXTRA }
