package com.motobayi.identity.adapter.out.keycloak;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Keycloak Admin API bağlantısı. Gizli anahtar ortam değişkeninden gelir (KEYCLOAK_CLIENT_SECRET). */
@ConfigurationProperties("motobayi.keycloak")
public record KeycloakProperties(String baseUrl, String realm, String clientId, String clientSecret) {
}
