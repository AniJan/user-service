package com.devicemon.user.client;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Service account of the confidential client "devicemon-user-service"; in Keycloak it holds the
 * realm-management roles manage-users, view-users, query-users, view-realm and nothing more.
 */
@ConfigurationProperties(prefix = "keycloak.admin")
public record KeycloakProperties(
        @DefaultValue("http://localhost:8180") String serverUrl,
        @DefaultValue("devicemon") String realm,
        @DefaultValue("devicemon-user-service") String clientId,
        String clientSecret) {
}
