package com.condo.bootstrap;

import com.condo.common.TenantContext;
import com.condo.tenant.Tenant;
import com.condo.tenant.TenantRepository;
import com.condo.user.AppUser;
import com.condo.user.Role;
import com.condo.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Aprovisiona (de forma idempotente) un condominio y su administrador a partir de variables de entorno. */
@Component
public class BootstrapRunner implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(BootstrapRunner.class);
    private final BootstrapProperties p;
    private final TenantRepository tenants;
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public BootstrapRunner(BootstrapProperties p, TenantRepository tenants, UserRepository users, PasswordEncoder encoder) {
        this.p = p; this.tenants = tenants; this.users = users; this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        if (isBlank(p.tenantCode()) || isBlank(p.adminEmail()) || isBlank(p.adminPassword())) return;
        if (p.adminPassword().length() < 12) throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD debe tener al menos 12 caracteres");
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

    private static boolean isBlank(String s) { return s == null || s.isBlank(); }
}
