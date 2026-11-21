package com.condo.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

    public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {
        Optional<RefreshToken> findByTokenHash(String hash);

        @Transactional
        @Modifying(clearAutomatically = true)
        @Query("update RefreshToken r set r.revoked = true where r.userId = :userId and r.revoked = false")
        int revokeAllForUser(@Param("userId") UUID userId);

        /** Al suspender un condominio se cierran todas sus sesiones. */
        @Transactional
        @Modifying(clearAutomatically = true)
        @Query("update RefreshToken r set r.revoked = true where r.tenantId = :tenantId and r.revoked = false")
        int revokeAllForTenant(@Param("tenantId") UUID tenantId);
}
