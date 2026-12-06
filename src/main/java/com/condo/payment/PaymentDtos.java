package com.condo.payment;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;


public final class PaymentDtos {
    private PaymentDtos() {}

    /** allowCredit: confirma que un monto mayor al saldo pendiente deja el excedente como saldo a favor. */
    public record RegisterRequest(
            @NotNull(message = "Selecciona un apartamento") UUID apartmentId,
            @NotNull @DecimalMin(value = "0.01", message = "Debe ser mayor que cero") @Digits(integer = 12, fraction = 2) BigDecimal amount,
            @NotNull(message = "La fecha es obligatoria") LocalDate paymentDate,
            @NotNull(message = "Selecciona el método de pago") PaymentMethod method,
            @Size(max = 80) String reference,
            @Size(max = 300) String notes,
            boolean allowCredit) {}

    public record CancelRequest(
            @NotBlank(message = "Indica el motivo de la anulación") @Size(min = 5, max = 300, message = "Entre 5 y 300 caracteres") String reason) {}

    public record CreditResult(BigDecimal applied, BigDecimal balance, BigDecimal creditBalance) {}

    public record Allocation(UUID feeId, String period, String concept, BigDecimal amount) {}

    public record Response(UUID id, long number, String receipt, UUID apartmentId, String apartmentCode, String ownerName,
                           BigDecimal amount, LocalDate paymentDate, PaymentMethod method, String reference, String notes,
                           PaymentStatus status, Instant cancelledAt, String cancelledBy, String cancelReason,
                           BigDecimal creditAmount, BigDecimal creditRemaining, List<Allocation> allocations) {
        public static Response of(Payment p) {
            return new Response(p.getId(), p.getNumber(), p.receiptNumber(), p.getApartment().getId(), p.getApartment().getCode(),
                    p.getApartment().getOwner().getFullName(), p.getAmount(), p.getPaymentDate(), p.getMethod(), p.getReference(),
                    p.getNotes(), p.getStatus(), p.getCancelledAt(), p.getCancelledBy(), p.getCancelReason(),
                    p.getCreditAmount(), p.getCreditRemaining(),
                    p.getAllocations().stream().map(a -> new Allocation(a.getFee().getId(), a.getFee().getPeriod(),
                            a.getFee().getConcept(), a.getAmount())).toList());
        }
    }
}
