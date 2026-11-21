package com.condo.bootstrap;

import com.condo.common.TenantContext;
import com.condo.tenant.Tenant;
import com.condo.tenant.TenantRepository;
import com.condo.user.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Aprovisiona de forma idempotente, desde variables de entorno:
 *  1) el administrador de la plataforma (quien crea condominios desde la UI), y
 *  2) opcionalmente un primer condominio con su administrador.
 */
@Component
public class BootstrapRunner implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapRunner.class);
    private final BootstrapProperties p;
    private final TenantRepository tenants;
    private final UserRepository users;
    private final PlatformAdminRepository platformAdmins;
    private final PasswordEncoder encoder;

    public BootstrapRunner(BootstrapProperties p, TenantRepository tenants, UserRepository users,
                           PlatformAdminRepository platformAdmins, PasswordEncoder encoder) {
        this.p = p; this.tenants = tenants; this.users = users; this.platformAdmins = platformAdmins; this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        bootstrapPlatformAdmin();
        bootstrapTenant();
    }

    private void bootstrapPlatformAdmin() {
        if (isBlank(p.platformEmail()) || isBlank(p.platformPassword())) return;
        requireStrong(p.platformPassword(), "BOOTSTRAP_PLATFORM_PASSWORD");
        if (platformAdmins.findByEmailIgnoreCase(p.platformEmail()).isPresent()) return;
        PlatformAdmin a = new PlatformAdmin();
        a.setEmail(p.platformEmail().trim());
        a.setFullName(isBlank(p.platformName()) ? "Administrador de plataforma" : p.platformName());
        a.setPasswordHash(encoder.encode(p.platformPassword()));
        platformAdmins.save(a);
        log.info("Administrador de plataforma '{}' creado", a.getEmail());
    }

    private void bootstrapTenant() {
        if (isBlank(p.tenantCode()) || isBlank(p.adminEmail()) || isBlank(p.adminPassword())) return;
        requireStrong(p.adminPassword(), "BOOTSTRAP_ADMIN_PASSWORD");
        Tenant tenant = tenants.findByCodeIgnoreCase(p.tenantCode()).orElseGet(() -> {
            Tenant t = new Tenant();
            t.setCode(p.tenantCode().trim().toLowerCase());
            t.setName(isBlank(p.tenantName()) ? p.tenantCode() : p.tenantName());
            log.info("Creando condominio '{}'", t.getCode());
            return tenants.save(t);
        });
        TenantContext.set(tenant.getId());
        try {
            if (users.findByEmailIgnoreCase(p.adminEmail()).isEmpty()) {
                AppUser u = new AppUser();
                u.setEmail(p.adminEmail().trim());
                u.setFullName(p.adminName());
                u.setRole(Role.ADMIN);
                u.setPasswordHash(encoder.encode(p.adminPassword()));
                users.save(u);
                log.info("Administrador '{}' creado para '{}'", u.getEmail(), tenant.getCode());
            }
        } finally {
            TenantContext.clear();
        }
    }


    private static void requireStrong(String pwd, String name) {
        if (pwd.length() < 12) throw new IllegalStateException(name + " debe tener al menos 12 caracteres");
    }

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
