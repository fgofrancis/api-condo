package com.condo.portal;

import com.condo.common.ApiException;
import com.condo.common.TenantContext;
import com.condo.owner.OwnerRepository;
import com.condo.portal.PortalDtos.ActivationInfo;
import com.condo.tenant.Tenant;
import com.condo.tenant.TenantRepository;
import com.condo.user.*;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Activación pública con token de un solo uso. Sin @Transactional de clase: el tenant se fija antes de abrir la sesión.
 * Mensaje de error único para token inexistente, usado o vencido (no revela cuál).
 */
@Service
public class ActivationService {

    private static final Logger log =
            LoggerFactory.getLogger(ActivationService.class);

    private static final String INVALID = "El enlace no es válido o ya venció. Pide uno nuevo a la administración.";
    private final AccountTokenRepository tokens;
    private final UserRepository users;
    private final OwnerRepository owners;
    private final TenantRepository tenants;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;

    public ActivationService(AccountTokenRepository tokens, UserRepository users, OwnerRepository owners,
                             TenantRepository tenants, RefreshTokenRepository refreshTokens, PasswordEncoder encoder) {
        this.tokens = tokens; this.users = users; this.owners = owners; this.tenants = tenants;
        this.refreshTokens = refreshTokens; this.encoder = encoder;
    }

    public ActivationInfo check(String rawToken) {
        AccountToken t = usable(rawToken);

        // fgo
        log.info(
                "Token válido tenantId={} userId={}",
                t.getTenantId(),
                t.getUserId());

        Tenant tenant = tenants.findById(t.getTenantId()).filter(Tenant::isActive)
                .orElseThrow(() ->{
                    log.warn("Tenant no encontrado o inactivo. tenantId={}",
                            t.getTenantId());
                    return  ApiException.business(INVALID);
                });
        TenantContext.set(t.getTenantId());
        try {
            AppUser u = users.findOneById(t.getUserId())
                    .orElseThrow(() -> {
                        log.warn(
                                "Usuario no encontrado. userId={}",
                                t.getUserId());
                        return ApiException.business(INVALID);
                    });
            String ownerName = u.getOwnerId() == null ? u.getFullName()
                    : owners.findOneById(u.getOwnerId()).map(o -> o.getFullName()).orElse(u.getFullName());
            return new ActivationInfo(u.getEmail(), ownerName, tenant.getName(), tenant.getCode());
        } finally { TenantContext.clear(); }
    }

    public ActivationInfo activate(String rawToken, String password) {
        AccountToken t = usable(rawToken);
        Tenant tenant = tenants.findById(t.getTenantId()).filter(Tenant::isActive).orElseThrow(() -> ApiException.business(INVALID));
        if (tokens.claim(t.getId(), Instant.now()) != 1) throw ApiException.business(INVALID);   // reclamo atómico: un solo uso
        TenantContext.set(t.getTenantId());
        try {
            AppUser u = users.findOneById(t.getUserId()).orElseThrow(() -> ApiException.business(INVALID));
            u.setPasswordHash(encoder.encode(password));
            u.setEnabled(true); u.setActivated(true); u.resetFailures();
            users.save(u);
            refreshTokens.revokeAllForUser(u.getId());
            return new ActivationInfo(u.getEmail(), u.getFullName(), tenant.getName(), tenant.getCode());
        } finally { TenantContext.clear(); }
    }

    private AccountToken usable(String raw) {
//        AccountToken t = tokens.findByTokenHash(PortalAccessService.hash(raw.trim())).orElseThrow(() -> ApiException.business(INVALID));
//        if (t.getUsedAt() != null || t.getExpiresAt().isBefore(Instant.now())) throw ApiException.business(INVALID);
        String hash = PortalAccessService.hash(raw.trim());

        log.info("Token recibido={}", raw);
        log.info("Hash calculado={}", hash);

        AccountToken t = tokens.findByTokenHash(hash)
                .orElseThrow(() -> {
                    log.warn("Token NO encontrado en account_tokens");
                    return ApiException.business(INVALID);
                });

        log.info(
                "Token encontrado. id={} expiresAt={} usedAt={}",
                t.getId(),
                t.getExpiresAt(),
                t.getUsedAt());

        if (t.getUsedAt() != null) {
            log.warn("Token ya utilizado");
            throw ApiException.business(INVALID);
        }

        if (t.getExpiresAt().isBefore(Instant.now())) {
            log.warn(
                    "Token expirado. expiresAt={} now={}",
                    t.getExpiresAt(),
                    Instant.now());
            throw ApiException.business(INVALID);
        }
        return t;
    }
}
