package com.condo.common;

import java.util.UUID;

/** Tenant (condominio) de la petición en curso. Solo se establece desde un JWT validado o desde flujos internos. */
public final class TenantContext {
    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();
    private TenantContext() {}
    public static void set(UUID tenantId) { CURRENT.set(tenantId); }
    public static UUID get() { return CURRENT.get(); }
    public static UUID require() {
        UUID id = CURRENT.get();
        if (id == null) throw new IllegalStateException("No hay tenant en el contexto");
        return id;
    }
    public static void clear() { CURRENT.remove(); }
}
