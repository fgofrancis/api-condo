package com.condo.levy;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class LevyDtos {
    private LevyDtos() {}

    /** apartmentIds vacío o nulo = todos los apartamentos activos. */
    public record CreateRequest(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 100) String name,
            @Size(max = 300) String description,
            @Size(max = 120) String approvalReference,
            @NotNull(message = "Selecciona cómo se reparte") LevyDistribution distribution,
            @NotNull(message = "Indica el monto") @DecimalMin(value = "0.01", message = "Debe ser mayor que cero") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @Min(value = 1, message = "Mínimo 1 cuota") @Max(value = 36, message = "Máximo 36 cuotas") int installments,
            @NotNull(message = "La fecha del primer vencimiento es obligatoria") LocalDate firstDueDate,
            boolean applyLateFee,
            @Size(max = 2000) List<UUID> apartmentIds) {}

    public record CancelRequest(
            @NotBlank(message = "Indica el motivo") @Size(min = 5, max = 300, message = "Entre 5 y 300 caracteres") String reason) {}

    public record PreviewRow(UUID apartmentId, String apartmentCode, String ownerName, BigDecimal share, BigDecimal firstInstallment) {}

    public record Preview(int apartments, int installments, BigDecimal total, LocalDate firstDue, LocalDate lastDue,
                          BigDecimal minShare, BigDecimal maxShare, boolean truncated, List<PreviewRow> rows) {}

    public record Summary(UUID id, String name, String description, String approvalReference, LevyDistribution distribution,
                          BigDecimal amount, int installments, LocalDate firstDueDate, boolean applyLateFee, int apartmentsCount,
                          BigDecimal totalAmount, BigDecimal billed, BigDecimal collected, BigDecimal pending, LevyStatus status,
                          Instant createdAt, String createdBy, Instant cancelledAt, String cancelledBy, String cancelReason) {}

    public record ApartmentRow(UUID apartmentId, String apartmentCode, String ownerName, BigDecimal assigned, BigDecimal paid, BigDecimal pending) {}

    public record Detail(Summary summary, List<ApartmentRow> rows) {}
}
