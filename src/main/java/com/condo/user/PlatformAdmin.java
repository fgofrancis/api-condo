package com.condo.user;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** Operador de la plataforma. No pertenece a ningún condominio (sin @TenantId). */
@Entity @Table(name = "platform_admins") @Getter @Setter
public class PlatformAdmin {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @Column(nullable = false) private String email;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    private boolean enabled = true;
    @Column(name = "failed_attempts") private int failedAttempts;
    @Column(name = "locked_until") private Instant lockedUntil;
    @Version private long version;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();

    public boolean isLocked(Instant now) { return lockedUntil != null && now.isBefore(lockedUntil); }
    public void registerFailure(int max, Duration lock, Instant now) {
        failedAttempts++;
        if (failedAttempts >= max) { lockedUntil = now.plus(lock); failedAttempts = 0; }
    }
    public void resetFailures() { failedAttempts = 0; lockedUntil = null; }
}
