package com.condo.fee;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class FeeDtos {
    private FeeDtos() {}
    public static final String PERIOD = "^\\d{4}-(0[1-9]|1[0-2])$";

    public record GenerateRequest(
            @NotBlank @Pattern(regexp = PERIOD, message = "Periodo inválido (AAAA-MM)") String period,
            @NotNull(message = "La fecha de vencimiento es obligatoria") LocalDate dueDate,
            @Size(max = 120) String concept) {}
    public record GenerateResult(int created, int skipped) {}

    public record CreateRequest(
            @NotNull UUID apartmentId,
            @NotBlank @Pattern(regexp = PERIOD, message = "Periodo inválido (AAAA-MM)") String period,
            @NotBlank(message = "El concepto es obligatorio") @Size(max = 120) String concept,
            @NotNull @DecimalMin(value = "0.01", message = "Debe ser mayor que cero") @Digits(integer = 12, fraction = 2) BigDecimal amount,
            @NotNull LocalDate dueDate) {}

    public record WaiveRequest(
            @NotBlank(message = "Indica el motivo") @Size(min = 5, max = 300, message = "Entre 5 y 300 caracteres") String reason) {}

    public record Response(UUID id, UUID apartmentId, String apartmentCode, String ownerName, String period, String concept,
                           BigDecimal amount, BigDecimal paidAmount, BigDecimal remaining, LocalDate dueDate, FeeStatus status, boolean overdue,
                           FeeKind kind, String waiveReason) {
        public static Response of(Fee f, LocalDate today) {
            boolean overdue = (f.getStatus() == FeeStatus.PENDING || f.getStatus() == FeeStatus.PARTIAL) && f.getDueDate().isBefore(today);
            return new Response(f.getId(), f.getApartment().getId(), f.getApartment().getCode(), f.getApartment().getOwner().getFullName(),
                    f.getPeriod(), f.getConcept(), f.getAmount(), f.getPaidAmount(), f.remaining(), f.getDueDate(), f.getStatus(), overdue,
                    f.getKind(), f.getWaiveReason());
        }
    }
}
