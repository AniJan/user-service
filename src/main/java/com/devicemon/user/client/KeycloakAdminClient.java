package com.devicemon.user.client;

import com.devicemon.common.web.BusinessRuleException;
import com.devicemon.events.UserRole;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Thin client for the Keycloak Admin REST API (no keycloak-admin-client dependency:
 * it drags in RESTEasy and pins Jackson versions).
 * Authenticates with client credentials and caches the token.
 */
@Component
public class KeycloakAdminClient {

    private final RestClient http;
    private final KeycloakProperties props;
    private volatile CachedToken token;

    public KeycloakAdminClient(RestClient.Builder builder, KeycloakProperties props) {
        this.http = builder.baseUrl(props.serverUrl()).build();
        this.props = props;
    }

    /** User attribute mapped into the access token as claim {@code customer_org_id}. Admin-editable only. */
    public static final String CUSTOMER_ORG_ATTRIBUTE = "customer_org_id";

    /** Creates an enabled user with the given realm role. Returns the Keycloak user id. */
    public UUID createUser(String email, String name, String initialPassword, UserRole role, UUID customerOrgId) {
        String[] names = splitName(name);
        Map<String, Object> body = new HashMap<>();
        body.put("username", email);
        body.put("email", email);
        body.put("emailVerified", true);
        body.put("enabled", true);
        body.put("firstName", names[0]);
        body.put("lastName", names[1]);
        body.put("attributes", orgAttributes(customerOrgId));
        // Production: omit the password and trigger the UPDATE_PASSWORD required action
        // via PUT /users/{id}/execute-actions-email so no admin ever knows it.
        body.put("credentials", List.of(Map.of("type", "password", "value", initialPassword, "temporary", false)));
        URI location;
        try {
            location = http.post().uri(adminPath("/users"))
                    .headers(h -> h.setBearerAuth(accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity()
                    .getHeaders().getLocation();
        } catch (HttpClientErrorException.Conflict e) {
            throw new BusinessRuleException("email-taken", "A user with email " + email + " already exists");
        }
        if (location == null) {
            throw new IllegalStateException("Keycloak did not return the new user's location");
        }
        String path = location.getPath();
        UUID id = UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
        assignRealmRole(id, role);
        return id;
    }

    public void updateName(UUID userId, String name) {
        String[] names = splitName(name);
        modifyUser(userId, rep -> {
            rep.put("firstName", names[0]);
            rep.put("lastName", names[1]);
        });
    }

    /**
     * Changes role and customer organization together, then revokes sessions so the next token
     * carries both new claims.
     */
    public void changeRoleAndOrganization(UUID userId, UserRole from, UserRole to, UUID customerOrgId) {
        modifyUser(userId, rep -> rep.put("attributes", mergeOrgAttribute(rep.get("attributes"), customerOrgId)));
        if (from != to) {
            assignRealmRole(userId, to);
            http.method(HttpMethod.DELETE).uri(adminPath("/users/" + userId + "/role-mappings/realm"))
                    .headers(h -> h.setBearerAuth(accessToken()))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(List.of(role(from)))
                    .retrieve().toBodilessEntity();
        }
        logout(userId);
    }

    public void setEnabled(UUID userId, boolean enabled) {
        modifyUser(userId, rep -> rep.put("enabled", enabled));
        if (!enabled) {
            logout(userId);
        }
    }

    /**
     * Read-modify-write of the full user representation. With Keycloak's declarative user profile
     * a partial PUT can drop or fail validation of attributes it did not contain.
     */
    @SuppressWarnings("unchecked")
    private void modifyUser(UUID userId, Consumer<Map<String, Object>> change) {
        Map<String, Object> rep = http.get().uri(adminPath("/users/" + userId))
                .headers(h -> h.setBearerAuth(accessToken()))
                .retrieve().body(Map.class);
        if (rep == null) {
            throw new IllegalStateException("Keycloak user " + userId + " not found");
        }
        Map<String, Object> copy = new HashMap<>(rep);
        change.accept(copy);
        http.put().uri(adminPath("/users/" + userId))
                .headers(h -> h.setBearerAuth(accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(copy)
                .retrieve().toBodilessEntity();
    }

    private static Map<String, List<String>> orgAttributes(UUID customerOrgId) {
        return customerOrgId == null ? Map.of() : Map.of(CUSTOMER_ORG_ATTRIBUTE, List.of(customerOrgId.toString()));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mergeOrgAttribute(Object existing, UUID customerOrgId) {
        Map<String, Object> attributes = existing instanceof Map<?, ?> m
                ? new HashMap<>((Map<String, Object>) m) : new HashMap<>();
        if (customerOrgId == null) {
            attributes.remove(CUSTOMER_ORG_ATTRIBUTE);
        } else {
            attributes.put(CUSTOMER_ORG_ATTRIBUTE, List.of(customerOrgId.toString()));
        }
        return attributes;
    }

    /** Compensation when the local part of a user creation fails. */
    public void deleteUser(UUID userId) {
        try {
            http.delete().uri(adminPath("/users/" + userId))
                    .headers(h -> h.setBearerAuth(accessToken()))
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ignored) {
            // already gone
        }
    }

    private void logout(UUID userId) {
        http.post().uri(adminPath("/users/" + userId + "/logout"))
                .headers(h -> h.setBearerAuth(accessToken()))
                .retrieve().toBodilessEntity();
    }

    private void assignRealmRole(UUID userId, UserRole role) {
        http.post().uri(adminPath("/users/" + userId + "/role-mappings/realm"))
                .headers(h -> h.setBearerAuth(accessToken()))
                .contentType(MediaType.APPLICATION_JSON)
                .body(List.of(role(role)))
                .retrieve().toBodilessEntity();
    }

    private RoleRepresentation role(UserRole role) {
        return http.get().uri(adminPath("/roles/" + role.name()))
                .headers(h -> h.setBearerAuth(accessToken()))
                .retrieve().body(RoleRepresentation.class);
    }

    private String adminPath(String suffix) {
        return "/admin/realms/" + props.realm() + suffix;
    }

    private String accessToken() {
        CachedToken current = token;
        if (current != null && Instant.now().isBefore(current.expiresAt())) {
            return current.value();
        }
        synchronized (this) {
            if (token == null || !Instant.now().isBefore(token.expiresAt())) {
                var form = new LinkedMultiValueMap<String, String>();
                form.add("grant_type", "client_credentials");
                form.add("client_id", props.clientId());
                form.add("client_secret", props.clientSecret());
                TokenResponse response = http.post()
                        .uri("/realms/" + props.realm() + "/protocol/openid-connect/token")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .body(form)
                        .retrieve()
                        .onStatus(s -> s.value() == 401, (req, res) -> {
                            throw new IllegalStateException("Keycloak rejected the user-service client credentials");
                        })
                        .body(TokenResponse.class);
                // Refresh 30 s early to avoid using a token that expires in flight.
                token = new CachedToken(response.accessToken(), Instant.now().plusSeconds(response.expiresIn() - 30));
            }
            return token.value();
        }
    }

    private static String[] splitName(String name) {
        String trimmed = name.trim();
        int space = trimmed.indexOf(' ');
        return space < 0 ? new String[] {trimmed, ""}
                : new String[] {trimmed.substring(0, space), trimmed.substring(space + 1).trim()};
    }

    private record CachedToken(String value, Instant expiresAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenResponse(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("expires_in") long expiresIn) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RoleRepresentation(String id, String name) {
    }
}
