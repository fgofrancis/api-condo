package com.condo.apartment;

import com.condo.payment.Payment;
import com.condo.payment.PaymentDtos;
import com.condo.payment.PaymentMethod;
import com.condo.payment.PaymentStatus;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ApartmentDtos {
    private ApartmentDtos() {}
    public record Request(
            @NotBlank(message = "El código es obligatorio") @Size(max = 30) String code,
            @Size(max = 200) String description,
            @NotNull(message = "Selecciona un propietario") UUID ownerId,
            @NotNull(message = "El monto de la cuota es obligatorio")
            @DecimalMin(value = "0.00", message = "No puede ser negativo") @Digits(integer = 12, fraction = 2) BigDecimal feeAmount) {}
    public record Response(UUID id, String code, String description, UUID ownerId, String ownerName,
                           BigDecimal feeAmount, BigDecimal balance, BigDecimal creditBalance, boolean active) {
        public static Response of(Apartment a) {
            return new Response(a.getId(), a.getCode(), a.getDescription(), a.getOwner().getId(), a.getOwner().getFullName(),
                    a.getFeeAmount(), a.getBalance(), a.getCreditBalance(), a.isActive());
        }
    }
    public record Summary(long activeApartments, long withDebt, BigDecimal totalBalance, BigDecimal totalCredit) {}
}
