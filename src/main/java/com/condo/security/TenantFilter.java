package com.condo.security;

import com.condo.common.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fija el tenant EXCLUSIVAMENTE a partir del claim firmado "tenant_id" del JWT ya validado.
 * Los tokens de plataforma no llevan tenant_id (el decoder garantiza que solo ellos pueden omitirlo).
 * Nunca se acepta el tenant desde cabeceras, query params ni body.
 * No es @Component a propósito: se registra solo dentro de la cadena de Spring Security.
 */
public class TenantFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        try {
            Authentication a = SecurityContextHolder.getContext().getAuthentication();
            if (a instanceof JwtAuthenticationToken jwt) {
                String tenant = jwt.getToken().getClaimAsString("tenant_id");
                if (tenant != null){
                    try {
                        TenantContext.set(UUID.fromString(jwt.getToken().getClaimAsString("tenant_id")));
                    } catch (RuntimeException e) {
                        res.sendError(HttpServletResponse.SC_UNAUTHORIZED);
                        return;
                    }
                }
            }
            chain.doFilter(req, res);
        } finally {
            TenantContext.clear();
        }
    }
}
