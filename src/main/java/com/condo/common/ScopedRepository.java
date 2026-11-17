package com.condo.common;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * Usar SIEMPRE findOneById en lugar de findById: al ser una consulta JPQL garantiza que se aplique
 * el filtro de tenant (defensa en profundidad frente a IDOR entre condominios).
 */
@NoRepositoryBean
public interface ScopedRepository<T> extends JpaRepository<T, UUID> {
    Optional<T> findOneById(UUID id);
}
