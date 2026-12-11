package com.condo.portal;

import com.condo.common.ApiException;
import com.condo.common.CurrentUser;
import com.condo.security.SecurityProperties;
import com.condo.user.AppUser;
import com.condo.user.RefreshTokenRepository;
import com.condo.user.UserRepository;
import java.time.Instant;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Cambio de contraseña del usuario autenticado (cualquier rol del condominio).
 * Sin @Transactional: un intento fallido debe conservar su contador de bloqueo aunque se lance la excepción.
 */
@Service
public class AccountService {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final SecurityProperties props;

    public AccountService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordEncoder encoder, SecurityProperties props) {
        this.users = users; this.refreshTokens = refreshTokens; this.encoder = encoder; this.props = props;
    }

    public void changePassword(String current, String next) {
        AppUser u = users.findOneById(CurrentUser.id()).orElseThrow(() -> ApiException.unauthorized("Sesión expirada"));
        Instant now = Instant.now();
        if (u.isLocked(now)) throw ApiException.business("Cuenta bloqueada temporalmente. Intenta más tarde.");
        if (!encoder.matches(current, u.getPasswordHash())) {
            u.registerFailure(props.maxFailedAttempts(), props.lockDuration(), now);
            users.save(u);
            throw ApiException.business("La contraseña actual no es correcta");
        }
        if (encoder.matches(next, u.getPasswordHash())) throw ApiException.business("La nueva contraseña debe ser distinta de la actual");
        u.setPasswordHash(encoder.encode(next));
        u.resetFailures();
        users.save(u);
        refreshTokens.revokeAllForUser(u.getId());   // cierra todas las sesiones; deberá iniciar de nuevo
    }
}
