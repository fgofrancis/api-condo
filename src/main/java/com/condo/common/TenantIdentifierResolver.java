package com.condo.common;

import java.util.Map;
import java.util.UUID;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

/**
 * Multi-tenancy por discriminador: Hibernate añade "tenant_id = ?" a todas las consultas de entidades
 * con @TenantId y lo rellena al insertar. Si no hay tenant se usa un UUID nulo que no existe en
 * "tenants": no devuelve filas y la FK impide insertar.
 */
@Component
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<UUID>, HibernatePropertiesCustomizer {
    public static final UUID NONE = new UUID(0L, 0L);

    @Override public UUID resolveCurrentTenantIdentifier() {
        UUID t = TenantContext.get();
        return t != null ? t : NONE;
    }
    @Override public boolean validateExistingCurrentSessions() { return true; }
    @Override public void customize(Map<String, Object> props) {
        props.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
