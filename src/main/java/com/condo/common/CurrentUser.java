package com.condo.common;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public final class CurrentUser {
    private CurrentUser() {}
    private static JwtAuthenticationToken jwt() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        return a instanceof JwtAuthenticationToken t ? t : null;
    }
    public static String emailOrSystem() {
        JwtAuthenticationToken t = jwt();
        return t == null ? "system" : t.getToken().getClaimAsString("email");
    }
    public static UUID id() {
        JwtAuthenticationToken t = jwt();
        return t == null ? null : UUID.fromString(t.getToken().getSubject());
    }
}
