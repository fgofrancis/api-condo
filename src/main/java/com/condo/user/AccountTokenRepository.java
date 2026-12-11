package com.condo.user;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AccountTokenRepository extends JpaRepository<AccountToken, UUID> {
    Optional<AccountToken> findByTokenHash(String hash);

    /** Reclamo atómico: solo uno gana aunque el enlace se use dos veces a la vez. Devuelve 1 si lo reclamó. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update AccountToken t set t.usedAt = :now where t.id = :id and t.usedAt is null and t.expiresAt > :now")
    int claim(@Param("id") UUID id, @Param("now") Instant now);

    /** Una nueva invitación deja sin efecto las anteriores. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update AccountToken t set t.usedAt = :now where t.userId = :userId and t.usedAt is null")
    int invalidateForUser(@Param("userId") UUID userId, @Param("now") Instant now);
}
