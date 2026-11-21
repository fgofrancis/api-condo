package com.condo.auth;

import com.condo.common.ApiException;
import com.condo.security.SecurityProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String COOKIE = "condo_rt";
    private final AuthService auth;
    private final SecurityProperties props;

    public AuthController(AuthService auth, SecurityProperties props) { this.auth = auth; this.props = props; }

    @PostMapping("/login")
    public ResponseEntity<AuthDtos.AuthResponse> login(@Valid @RequestBody AuthDtos.LoginRequest r) {
        return respond(auth.login(r.tenantCode(), r.email(), r.password()));
    }

    @PostMapping("/platform/login")
    public ResponseEntity<AuthDtos.AuthResponse> platformLogin(@Valid @RequestBody AuthDtos.PlatformLoginRequest r) {
        return respond(auth.platformLogin(r.email(), r.password()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthDtos.AuthResponse> refresh(HttpServletRequest req) {
        requireXhr(req);
        return respond(auth.refresh(cookie(req)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest req) {
        requireXhr(req);
        auth.logout(cookie(req));
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, build("", Duration.ZERO).toString()).build();
    }

    @GetMapping("/me")
    public AuthDtos.Profile me(@AuthenticationPrincipal Jwt jwt) {
        return new AuthDtos.Profile(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("email"), jwt.getClaimAsString("name"),
                jwt.getClaimAsStringList("roles").get(0), jwt.getClaimAsString("tenant_name"));
    }

    private ResponseEntity<AuthDtos.AuthResponse> respond(AuthService.Session s) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, build(s.refreshToken(), props.refreshTokenTtl()).toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(s.body());
    }

    /** HttpOnly (JS no la lee), Secure, SameSite=Strict y limitada a /api/auth. */
    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(props.cookieSecure())
                .sameSite("Strict").path("/api/auth").maxAge(maxAge).build();
    }

    private String cookie(HttpServletRequest req) {
        if (req.getCookies() == null) return null;
        for (var c : req.getCookies()) if (COOKIE.equals(c.getName())) return c.getValue();
        return null;
    }

    /** Un formulario cross-site no puede añadir cabeceras personalizadas sin pasar por CORS. */
    private void requireXhr(HttpServletRequest req) {
        if (!"XMLHttpRequest".equals(req.getHeader("X-Requested-With")))
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN, "Solicitud no permitida");
    }
}
