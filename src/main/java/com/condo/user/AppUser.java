package com.condo.user;

import com.condo.common.TenantEntity;
import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "app_users") @Getter @Setter
public class AppUser extends TenantEntity {
    @Column(nullable = false) private String email;
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private Role role;
    private boolean enabled = true;
    @Column(name = "failed_attempts") private int failedAttempts;
    @Column(name = "locked_until") private Instant lockedUntil;
    /** Solo para rol OWNER: la ficha de propietario a la que pertenece esta cuenta. */
    @Column(name = "owner_id") private java.util.UUID ownerId;
    /** false = invitado que todavía no definió su contraseña. */
    private boolean activated = true;

    public boolean isLocked(Instant now) { return lockedUntil != null && now.isBefore(lockedUntil); }
    public void registerFailure(int max, Duration lock, Instant now) {
        failedAttempts++;
        if (failedAttempts >= max) { lockedUntil = now.plus(lock); failedAttempts = 0; }
    }
    public void resetFailures() { failedAttempts = 0; lockedUntil = null; }
}

