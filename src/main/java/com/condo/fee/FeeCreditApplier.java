package com.condo.fee;

import com.condo.apartment.Apartment;
import java.math.BigDecimal;

/**
 * Puerto para aplicar el saldo a favor de un apartamento a sus cuotas pendientes.
 * Lo implementa el módulo de pagos (dueño del crédito); fee solo conoce esta interfaz, así no hay dependencia circular.
 */
public interface FeeCreditApplier {
    /** Aplica FIFO el saldo a favor a las cuotas pendientes, recalcula saldo y crédito, y devuelve lo aplicado. */
    BigDecimal applyCredit(Apartment apartment);
}
