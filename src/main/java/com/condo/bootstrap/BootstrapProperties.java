package com.condo.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.bootstrap") //Busca todas las propiedades que comiencen por app.bootstrap y cárgalas en esta clase.
public record BootstrapProperties(String tenantCode, String tenantName, String adminEmail, String adminName, String adminPassword,
                                  String platformEmail, String platformName, String platformPassword) {}
