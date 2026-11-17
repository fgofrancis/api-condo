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
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;

/**
 * Deliberadamente SIN @Transactional a nivel de clase: el tenant debe quedar fijado en TenantContext
 * antes de que Hibernate abra la sesión que consulta usuarios (cada llamada a repositorio abre la suya).
 */
@Service
public class AuthService {
    private static final String GENERIC = "Credenciales inválidas o cuenta bloqueada temporalmente";
    private final SecureRandom random = new SecureRandom();
    private final TenantRepository tenants;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final SecurityProperties props;
    private final String dummyHash;

    public AuthService(TenantRepository tenants, UserRepository users, RefreshTokenRepository refreshTokens,
                       PasswordEncoder encoder, JwtEncoder jwtEncoder, SecurityProperties props) {
        this.tenants = tenants; this.users = users; this.refreshTokens = refreshTokens;
        this.encoder = encoder; this.jwtEncoder = jwtEncoder; this.props = props;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public record Session(AuthDtos.AuthResponse body, String refreshToken) {}

    public Session login(String tenantCode, String email, String password) {
        Optional<Tenant> tenant = tenants.findByCodeIgnoreCase(tenantCode.trim()).filter(Tenant::isActive);
        if (tenant.isEmpty()) { encoder.matches(password, dummyHash); throw ApiException.unauthorized(GENERIC); }
        TenantContext.set(tenant.get().getId());
        try {
            AppUser user = users.findByEmailIgnoreCase(email.trim()).orElse(null);
            if (user == null) { encoder.matches(password, dummyHash); throw ApiException.unauthorized(GENERIC); }
            Instant now = Instant.now();
            if (!user.isEnabled() || user.isLocked(now)) { encoder.matches(password, dummyHash); throw ApiException.unauthorized(GENERIC); }
            if (!encoder.matches(password, user.getPasswordHash())) {
                user.registerFailure(props.maxFailedAttempts(), props.lockDuration(), now);
                users.save(user);
                throw ApiException.unauthorized(GENERIC);
            }
            if (user.getFailedAttempts() > 0 || user.getLockedUntil() != null) { user.resetFailures(); users.save(user); }
            return issue(user, tenant.get());
        } finally {
            TenantContext.clear();
        }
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
        String access = jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        RefreshToken rt = new RefreshToken();
        rt.setUserId(user.getId()); rt.setTenantId(tenant.getId());
        rt.setTokenHash(hash(refresh)); rt.setExpiresAt(now.plus(props.refreshTokenTtl()));
        refreshTokens.save(rt);

        var profile = new AuthDtos.Profile(user.getId(), user.getEmail(), user.getFullName(), user.getRole().name(), tenant.getName());
        return new Session(new AuthDtos.AuthResponse(access, props.accessTokenTtl().toSeconds(), profile), refresh);
    }

    private static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
