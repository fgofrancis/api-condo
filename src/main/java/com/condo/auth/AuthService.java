package com.condo.auth;

import com.condo.common.ApiException;
import com.condo.common.TenantContext;
import com.condo.security.SecurityProperties;
import com.condo.tenant.Tenant;
import com.condo.tenant.TenantRepository;
import com.condo.user.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;

/**
 * Deliberadamente SIN @Transactional a nivel de clase: el tenant debe quedar fijado en TenantContext
 * antes de que Hibernate abra la sesión que consulta usuarios (cada llamada a repositorio abre la suya).
 */
@Slf4j // para poner msg de log
@Service
public class AuthService {
    private static final String GENERIC = "Credenciales inválidas o cuenta bloqueada temporalmente";
    private static final String EXPIRED = "Sesión expirada";
    private final SecureRandom random = new SecureRandom();
    private final TenantRepository tenants;
    private final UserRepository users;

    private final PlatformAdminRepository platformAdmins;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final SecurityProperties props;
    private final String dummyHash;

    public AuthService(TenantRepository tenants, UserRepository users, PlatformAdminRepository platformAdmins,
                       RefreshTokenRepository refreshTokens, PasswordEncoder encoder, JwtEncoder jwtEncoder,
                       SecurityProperties props) {
        this.tenants = tenants; this.users = users; this.platformAdmins = platformAdmins;
        this.refreshTokens = refreshTokens; this.encoder = encoder; this.jwtEncoder = jwtEncoder;
        this.props = props; this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public record Session(AuthDtos.AuthResponse body, String refreshToken) {}

    // ---------------- Login de usuarios de un condominio ----------------
    public Session login(String tenantCode, String email, String password) {

        log.info("Intento login tenantCode={} email={}",
                tenantCode, email);

        Optional<Tenant> tenant = tenants.findByCodeIgnoreCase(tenantCode.trim()).filter(Tenant::isActive);

        if (tenant.isEmpty()) {
            log.warn("Tenant no encontrado o inactivo. tenantCode={}",
                    tenantCode);

            encoder.matches(password, dummyHash);
            throw ApiException.unauthorized(GENERIC);
        }

        log.info("Tenant encontrado. id={} code={}",
                tenant.get().getId(),
                tenant.get().getCode());

        TenantContext.set(tenant.get().getId());
        try {
            AppUser user = users.findByEmailIgnoreCase(email.trim()).orElse(null);

            log.info("Usuario encontrado={}", user != null);

            if (user == null) {
                log.warn(
                        "Usuario no encontrado para tenant={} email={}",
                        tenant.get().getCode(),
                        email);

                encoder.matches(password, dummyHash);
                throw ApiException.unauthorized(GENERIC);
            }

            Instant now = Instant.now();
            log.info(
                    "Usuario={} enabled={} failedAttempts={} lockedUntil={}",
                    user.getEmail(),
                    user.isEnabled(),
                    user.getFailedAttempts(),
                    user.getLockedUntil());

            if (!user.isEnabled() || user.isLocked(now)) { encoder.matches(password, dummyHash); throw ApiException.unauthorized(GENERIC); }

            if (!encoder.matches(password, user.getPasswordHash())) {
                user.registerFailure(props.maxFailedAttempts(), props.lockDuration(), now);
                users.save(user);
                throw ApiException.unauthorized(GENERIC);
            }
//            boolean passwordMatch =
//                    encoder.matches(
//                            password,
//                            user.getPasswordHash());
//            log.info(
//                    "Password match para {} = {}",
//                    user.getEmail(),
//                    passwordMatch);
//            if (!passwordMatch) {
//                log.warn(
//                        "Password incorrecta para usuario={}",
//                        user.getEmail());
//
//                user.registerFailure(
//                        props.maxFailedAttempts(),
//                        props.lockDuration(),
//                        now);
//
//                users.save(user);
//
//                throw ApiException.unauthorized(GENERIC);
//            }

            if (user.getFailedAttempts() > 0 || user.getLockedUntil() != null) { user.resetFailures(); users.save(user); }
            return issue(user, tenant.get());
        } finally {
            TenantContext.clear();
        }
    }

    // ---------------- Login de administradores de plataforma ----------------
    public Session platformLogin(String email, String password) {
        PlatformAdmin admin = platformAdmins.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (admin == null) { encoder.matches(password, dummyHash); throw ApiException.unauthorized(GENERIC); }
        Instant now = Instant.now();
        if (!admin.isEnabled() || admin.isLocked(now)) { encoder.matches(password, dummyHash); throw ApiException.unauthorized(GENERIC); }
        if (!encoder.matches(password, admin.getPasswordHash())) {
            admin.registerFailure(props.maxFailedAttempts(), props.lockDuration(), now);
            platformAdmins.save(admin);
            throw ApiException.unauthorized(GENERIC);
        }
        if (admin.getFailedAttempts() > 0 || admin.getLockedUntil() != null) { admin.resetFailures(); platformAdmins.save(admin); }
        return issuePlatform(admin);
    }

    /** Rotación de refresh token con detección de reutilización: un token ya usado revoca toda la familia. */
    public Session refresh(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) throw ApiException.unauthorized("Sesión expirada");
        RefreshToken rt = refreshTokens.findByTokenHash(hash(rawToken)).orElseThrow(() -> ApiException.unauthorized("Sesión expirada"));
        if (rt.isRevoked()) {
            refreshTokens.revokeAllForUser(rt.getUserId());
            throw ApiException.unauthorized("Sesión expirada");
        }
        if (rt.getExpiresAt().isBefore(Instant.now())) throw ApiException.unauthorized("Sesión expirada");
        Tenant tenant = tenants.findById(rt.getTenantId()).filter(Tenant::isActive).orElseThrow(() -> ApiException.unauthorized("Sesión expirada"));
        TenantContext.set(rt.getTenantId());
        try {
            AppUser user = users.findOneById(rt.getUserId()).filter(u -> u.isEnabled() && !u.isLocked(Instant.now()))
                    .orElseThrow(() -> ApiException.unauthorized("Sesión expirada"));
            rt.setRevoked(true);
            refreshTokens.save(rt);
            return issue(user, tenant);
        } finally {
            TenantContext.clear();
        }
    }

    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        refreshTokens.findByTokenHash(hash(rawToken)).ifPresent(rt -> { rt.setRevoked(true); refreshTokens.save(rt); });
    }

    // ---------------- Emisión de tokens ----------------
    private Session issue(AppUser user, Tenant tenant) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer()).issuedAt(now).expiresAt(now.plus(props.accessTokenTtl()))
                .subject(user.getId().toString())
                .claim("tenant_id", tenant.getId().toString())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("tenant_name", tenant.getName())
                .claim("roles", List.of(user.getRole().name()))
                .build();

        String refresh = newRefreshToken(user.getId(), tenant.getId(), false, now);
        var profile = new AuthDtos.Profile(user.getId(), user.getEmail(), user.getFullName(), user.getRole().name(), tenant.getName());
        return new Session(new AuthDtos.AuthResponse(sign(claims), props.accessTokenTtl().toSeconds(), profile), refresh);
    }

    /** Token de plataforma: sin tenant_id, con ctx=platform y rol PLATFORM_ADMIN. */
    private Session issuePlatform(PlatformAdmin admin) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(props.issuer()).issuedAt(now).expiresAt(now.plus(props.accessTokenTtl()))
                .subject(admin.getId().toString())
                .claim("ctx", "platform")
                .claim("email", admin.getEmail())
                .claim("name", admin.getFullName())
                .claim("tenant_name", "Plataforma")
                .claim("roles", List.of("PLATFORM_ADMIN"))
                .build();
        String refresh = newRefreshToken(admin.getId(), null, true, now);
        var profile = new AuthDtos.Profile(admin.getId(), admin.getEmail(), admin.getFullName(), "PLATFORM_ADMIN", "Plataforma");
        return new Session(new AuthDtos.AuthResponse(sign(claims), props.accessTokenTtl().toSeconds(), profile), refresh);
    }

    private String sign(JwtClaimsSet claims) {
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private String newRefreshToken(UUID userId, UUID tenantId, boolean platform, Instant now) {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        RefreshToken rt = new RefreshToken();
        rt.setUserId(userId); rt.setTenantId(tenantId); rt.setPlatform(platform);
        rt.setTokenHash(hash(refresh)); rt.setExpiresAt(now.plus(props.refreshTokenTtl()));
        refreshTokens.save(rt);
        return refresh;
    }

    private static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
