package com.condo.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}
    public record LoginRequest(
            @NotBlank @Size(max = 40) String tenantCode,
            @NotBlank @Size(max = 160) String email,
            @NotBlank @Size(max = 128) String password) {}

    public record PlatformLoginRequest(
            @NotBlank @Size(max = 160) String email,
            @NotBlank @Size(max = 128) String password) {}

    public record Profile(UUID id, String email, String fullName, String role, String tenantName) {}
    public record AuthResponse(String accessToken, long expiresIn, Profile user) {}
}
