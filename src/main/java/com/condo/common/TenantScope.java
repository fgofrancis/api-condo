package com.condo.common;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * Ejecuta código "en nombre de" un condominio concreto (solo para flujos de plataforma ya autorizados).
 * Restaura el contexto anterior al terminar. Los métodos que lo usan NO deben ser @Transactional:
 * la sesión de Hibernate debe abrirse después de fijar el tenant.
 */
public final class TenantScope {
    private TenantScope() {}
    public static <T> T run(UUID tenantId, Supplier<T> action) {
        UUID previous = TenantContext.get();
        TenantContext.set(tenantId);
        try { return action.get(); }
        finally { if (previous == null) TenantContext.clear(); else TenantContext.set(previous); }
    }
}
