package com.condo.latefee;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class LateFeeDtos {
    private LateFeeDtos() {}
    public static final String PERIOD = "^\\d{4}-(0[1-9]|1[0-2])$";

    public record PolicyRequest(
            boolean enabled,
            @NotNull(message = "Selecciona el tipo de recargo") LateFeeType type,
            @NotNull(message = "Indica el valor") @DecimalMin(value = "0.0001", message = "Debe ser mayor que cero") @Digits(integer = 8, fraction = 4) BigDecimal value,
            @Min(value = 0, message = "No puede ser negativo") @Max(value = 90, message = "Máximo 90 días") int graceDays,
            @DecimalMin(value = "1", message = "El tope mínimo es 1%") @Digits(integer = 5, fraction = 2) BigDecimal capPercent) {}

    public record PolicyResponse(boolean enabled, LateFeeType type, BigDecimal value, int graceDays, BigDecimal capPercent) {}

    public record GenerateRequest(@Pattern(regexp = PERIOD, message = "Periodo inválido (AAAA-MM)") String period) {}

    public record Charge(UUID sourceFeeId, UUID apartmentId, String apartmentCode, String ownerName, String sourceConcept,
                         String sourcePeriod, LocalDate sourceDue, BigDecimal base, BigDecimal amount) {}

    public record Preview(String period, LocalDate asOf, int count, int apartments, BigDecimal total, boolean truncated, List<Charge> items) {}

    public record GenerateResult(String period, int created, int apartments, BigDecimal total) {}
}
