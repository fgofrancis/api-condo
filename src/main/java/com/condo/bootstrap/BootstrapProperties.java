package com.condo.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.bootstrap")
public record BootstrapProperties(String tenantCode, String tenantName, String adminEmail, String adminName, String adminPassword) {}
