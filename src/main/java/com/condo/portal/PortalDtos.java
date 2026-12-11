package com.condo.portal;

import com.condo.fee.FeeKind;
import com.condo.fee.FeeStatus;
import com.condo.payment.PaymentMethod;
import com.condo.payment.PaymentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PortalDtos {
    private PortalDtos() {}
    public static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).{12,128}$";
    public static final String PASSWORD_MSG = "Mínimo 12 caracteres, con letras y números";

    // ---- Administración del acceso (ADMIN del condominio) ----
    public enum AccessStatus { INVITED, ACTIVE, REVOKED }
    public record AccountRow(UUID ownerId, String email, AccessStatus status) {}
    public record Invite(String token, Instant expiresAt, String email) {}

    // ---- Activación (pública, con token de un solo uso) ----
    public record TokenRequest(@NotBlank @Size(max = 200) String token) {}
    public record ActivateRequest(@NotBlank @Size(max = 200) String token,
                                  @NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MSG) String password) {}
    public record ActivationInfo(String email, String ownerName, String tenantName, String tenantCode) {}

    // ---- Cambio de contraseña ----
    public record PasswordChange(@NotBlank @Size(max = 128) String currentPassword,
                                 @NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MSG) String newPassword) {}

    // ---- Lo que ve el propietario (solo lo necesario, sin campos internos) ----
    public record ApartmentCard(UUID id, String code, String description, BigDecimal feeAmount, BigDecimal balance,
                                BigDecimal creditBalance, BigDecimal overdue, LocalDate nextDue, BigDecimal nextDueAmount) {}
    public record Summary(String ownerName, String tenantName, BigDecimal totalBalance, BigDecimal totalCredit,
                          BigDecimal totalOverdue, List<ApartmentCard> apartments) {}
    public record FeeRow(UUID id, String period, String concept, FeeKind kind, BigDecimal amount, BigDecimal paidAmount,
                         BigDecimal remaining, LocalDate dueDate, FeeStatus status, boolean overdue) {}
    public record AllocationRow(String period, String concept, BigDecimal amount) {}
    public record PaymentRow(UUID id, String receipt, LocalDate paymentDate, PaymentMethod method, String reference,
                             BigDecimal amount, PaymentStatus status, BigDecimal creditAmount, List<AllocationRow> allocations) {}
}
