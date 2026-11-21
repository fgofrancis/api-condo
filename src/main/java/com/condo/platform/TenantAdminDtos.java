package com.condo.platform;

import com.condo.user.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TenantAdminDtos {
    private TenantAdminDtos() {}

    static final String CODE = "^[a-z0-9][a-z0-9-]{1,38}[a-z0-9]$";
    static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).{12,128}$";
    static final String PASSWORD_MSG = "Mínimo 12 caracteres, con letras y números";

    public record AdminInput(
            @NotBlank(message = "El nombre del administrador es obligatorio") @Size(max = 150) String fullName,
            @NotBlank(message = "El correo del administrador es obligatorio") @Email(message = "Correo inválido") @Size(max = 160) String email,
            @NotBlank(message = "La contraseña es obligatoria") @Pattern(regexp = PASSWORD, message = PASSWORD_MSG) String password) {}

    public record CreateRequest(
            @NotBlank(message = "El código es obligatorio")
            @Pattern(regexp = CODE, message = "Código: 3 a 40 caracteres, minúsculas, números y guiones") String code,
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 150) String name,
            @Size(max = 250) String address,
            @Email(message = "Correo de contacto inválido") @Size(max = 160) String contactEmail,
            @Size(max = 30) String phone,
            @NotNull(message = "Los datos del administrador son obligatorios") @Valid AdminInput admin) {}

    public record UpdateRequest(
            @NotBlank(message = "El nombre es obligatorio") @Size(max = 150) String name,
            @Size(max = 250) String address,
            @Email(message = "Correo de contacto inválido") @Size(max = 160) String contactEmail,
            @Size(max = 30) String phone) {}

    public record UserRequest(
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 160) String email,
            @NotNull(message = "Selecciona un rol") Role role,
            @NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MSG) String password) {}

    public record PasswordRequest(@NotBlank @Pattern(regexp = PASSWORD, message = PASSWORD_MSG) String password) {}

    public record TenantResponse(UUID id, String code, String name, String address, String contactEmail, String phone,
                                 boolean active, Instant createdAt, long apartments, BigDecimal totalBalance, long users) {}

    public record UserResponse(UUID id, String email, String fullName, Role role, boolean enabled, boolean locked) {}
}
