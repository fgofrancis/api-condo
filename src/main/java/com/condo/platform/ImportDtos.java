package com.condo.platform;

import java.math.BigDecimal;
import java.util.List;

public final class ImportDtos {
    private ImportDtos() {}

    /** Un hallazgo de la validación, localizado por hoja/fila/campo. */
    public record Issue(String sheet, Integer row, String field, String message, boolean error) {}

    /** Resultado de validar el archivo SIN escribir nada. */
    public record Report(boolean valid, int owners, int apartments, int fees, BigDecimal monthlyBilling, BigDecimal totalBalance,
                         int errorCount, int warningCount, boolean truncated, List<Issue> issues) {}

    public record Result(int owners, int apartments, int fees, BigDecimal totalBalance) {}
}
