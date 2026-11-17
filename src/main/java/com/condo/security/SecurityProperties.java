package com.condo.security;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.security")
public record SecurityProperties(
        String jwtSecret, String issuer, Duration accessTokenTtl, Duration refreshTokenTtl,
        boolean cookieSecure, List<String> allowedOrigins, int maxFailedAttempts, Duration lockDuration) {}
