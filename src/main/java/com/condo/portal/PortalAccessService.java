package com.condo.portal;

import com.condo.common.ApiException;
import com.condo.common.TenantContext;
import com.condo.owner.Owner;
import com.condo.owner.OwnerRepository;
import com.condo.portal.PortalDtos.*;
import com.condo.user.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Acceso de propietarios al portal (lo opera el ADMIN del condominio). Flujo: se crea una cuenta OWNER inactiva y un enlace
 * de UN SOLO USO (72 h); el propietario define su propia contraseña y el administrador nunca la conoce.
 * Volver a invitar sirve también como "olvidé mi contraseña" y deja sin efecto los enlaces anteriores.
 */
@Service
public class PortalAccessService {
    private static final Logger log =
            LoggerFactory.getLogger(PortalAccessService.class);

    static final Duration TTL = Duration.ofHours(72);
    private final SecureRandom random = new SecureRandom();
    private final OwnerRepository owners;
    private final UserRepository users;
    private final AccountTokenRepository tokens;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final Clock clock;

    public PortalAccessService(OwnerRepository owners, UserRepository users, AccountTokenRepository tokens,
                               RefreshTokenRepository refreshTokens, PasswordEncoder encoder, Clock clock) {
        this.owners = owners; this.users = users; this.tokens = tokens; this.refreshTokens = refreshTokens;
        this.encoder = encoder; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<AccountRow> list() {
        return users.findByRole(Role.OWNER).stream().map(u -> new AccountRow(u.getOwnerId(), u.getEmail(), status(u))).toList();
    }

    @Transactional
    public Invite invite(UUID ownerId) {
        Owner o = owners.findOneById(ownerId).orElseThrow(() -> ApiException.notFound("Propietario"));
        if (!o.isActive()) throw ApiException.business("El propietario está inactivo");
        if (o.getEmail() == null || o.getEmail().isBlank())
            throw ApiException.business("El propietario no tiene correo registrado. Agrégalo en su ficha para poder invitarlo.");
        String email = o.getEmail().trim();

        AppUser u = users.findByOwnerId(ownerId).orElse(null);
        if (u == null) {
            if (users.findByEmailIgnoreCase(email).isPresent()) throw ApiException.conflict("Ya existe un usuario con ese correo");
            u = new AppUser();
            u.setOwnerId(ownerId); u.setRole(Role.OWNER); u.setFullName(o.getFullName()); u.setEmail(email);
            u.setPasswordHash(encoder.encode(randomToken()));   // inutilizable hasta que el propietario defina la suya
            u.setEnabled(false); u.setActivated(false);
        } else if (!u.getEmail().equalsIgnoreCase(email)) {
            if (users.findByEmailIgnoreCase(email).isPresent()) throw ApiException.conflict("Ya existe un usuario con ese correo");
            u.setEmail(email);
        }
        u = users.save(u);

        // fgo
        users.flush();
        AppUser check = users.findOneById(u.getId()).orElse(null);

        log.info(
                "Usuario reconsultado inmediatamente = {}",
                check != null);

        log.info(
                "Usuario invitado id={} email={}",
                u.getId(),
                u.getEmail());

        Instant now = Instant.now(clock);
        tokens.invalidateForUser(u.getId(), now);
        String raw = randomToken();
        AccountToken t = new AccountToken();
        t.setTenantId(TenantContext.require()); t.setUserId(u.getId());
        t.setTokenHash(hash(raw)); t.setExpiresAt(now.plus(TTL));
        tokens.save(t);

        // fgo
        log.info(
                "Token creado userId={} tenantId={}",
                t.getUserId(),
                t.getTenantId());

        return new Invite(raw, t.getExpiresAt(), u.getEmail());
    }

    @Transactional
    public void revoke(UUID ownerId) {
        AppUser u = users.findByOwnerId(ownerId).orElseThrow(() -> ApiException.notFound("Acceso del propietario"));
        u.setEnabled(false);
        users.save(u);
        tokens.invalidateForUser(u.getId(), Instant.now(clock));
        refreshTokens.revokeAllForUser(u.getId());
    }

    private static AccessStatus status(AppUser u) {
        return !u.isActivated() ? AccessStatus.INVITED : u.isEnabled() ? AccessStatus.ACTIVE : AccessStatus.REVOKED;
    }

    private String randomToken() {
        byte[] b = new byte[32];
        random.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    static String hash(String raw) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
}
