package com.condo.user;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** Solo se guarda el hash SHA-256 del token; el valor real únicamente viaja en la cookie HttpOnly. */
@Entity @Table(name = "refresh_tokens") @Getter @Setter
public class RefreshToken {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(name = "tenant_id", nullable = false) private UUID tenantId;
    @Column(name = "token_hash", nullable = false, unique = true) private String tokenHash;
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    private boolean revoked;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
}
