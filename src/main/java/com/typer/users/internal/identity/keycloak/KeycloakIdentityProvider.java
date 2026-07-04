package com.typer.users.internal.identity.keycloak;

import com.typer.users.internal.identity.AuthTokens;
import com.typer.users.internal.identity.IdentityProvider;
import com.typer.users.internal.identity.NewIdentity;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.identity.exception.IdentityProviderException;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
@SuppressWarnings("java:S1075")
class KeycloakIdentityProvider implements IdentityProvider {

    private static final String TOKEN_PATH = "/realms/{realm}/protocol/openid-connect/token";
    private static final String USERS_PATH = "/admin/realms/{realm}/users";
    private static final String USER_PATH = "/admin/realms/{realm}/users/{id}";
    private static final String GRANT_TYPE = "grant_type";
    private static final String PASSWORD = "password";

    private final RestClient keycloakRestClient;
    private final KeycloakProperties properties;

    @Override
    public String createUser(NewIdentity identity) {
        String adminToken = obtainServiceAccountToken();
        ResponseEntity<Void> response;
        try {
            response = keycloakRestClient.post()
                    .uri(USERS_PATH, properties.realm())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(toRepresentation(identity))
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.Conflict _) {
            throw new IdentityConflictException("Login or email is already taken");
        } catch (RestClientResponseException e) {
            throw new IdentityProviderException("Keycloak user creation failed with status " + e.getStatusCode());
        }
        URI location = response.getHeaders().getLocation();
        if (location == null) {
            throw new IdentityProviderException("Keycloak did not return the created user location");
        }
        return extractId(location);
    }

    @Override
    public AuthTokens authenticate(String usernameOrEmail, String password) {
        MultiValueMap<String, String> form = baseClientForm();
        form.add(GRANT_TYPE, PASSWORD);
        form.add("username", usernameOrEmail);
        form.add(PASSWORD, password);
        form.add("scope", "openid");
        return toAuthTokens(requestUserToken(form));
    }

    @Override
    public AuthTokens refresh(String refreshToken) {
        MultiValueMap<String, String> form = baseClientForm();
        form.add(GRANT_TYPE, "refresh_token");
        form.add("refresh_token", refreshToken);
        return toAuthTokens(requestUserToken(form));
    }

    @Override
    public void deleteUser(String externalId) {
        try {
            String adminToken = obtainServiceAccountToken();
            keycloakRestClient.delete()
                    .uri(USER_PATH, properties.realm(), externalId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RuntimeException e) {
            log.error("Failed to delete Keycloak user {} during compensation", externalId, e);
        }
    }

    private String obtainServiceAccountToken() {
        MultiValueMap<String, String> form = baseClientForm();
        form.add(GRANT_TYPE, "client_credentials");
        try {
            KeycloakTokenResponse token = keycloakRestClient.post()
                    .uri(TOKEN_PATH, properties.realm())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(KeycloakTokenResponse.class);
            if (token == null || token.accessToken() == null) {
                throw new IdentityProviderException("Keycloak returned an empty service-account token");
            }
            return token.accessToken();
        } catch (RestClientResponseException e) {
            throw new IdentityProviderException("Keycloak service-account token request failed with status " + e.getStatusCode());
        }
    }

    private KeycloakTokenResponse requestUserToken(MultiValueMap<String, String> form) {
        try {
            KeycloakTokenResponse token = keycloakRestClient.post()
                    .uri(TOKEN_PATH, properties.realm())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(KeycloakTokenResponse.class);
            if (token == null || token.accessToken() == null) {
                throw new IdentityProviderException("Keycloak returned an empty token response");
            }
            return token;
        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.BadRequest _) {
            throw new InvalidCredentialsException("Invalid credentials");
        } catch (RestClientResponseException e) {
            throw new IdentityProviderException("Keycloak token request failed with status " + e.getStatusCode());
        }
    }

    private MultiValueMap<String, String> baseClientForm() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        return form;
    }

    private CreateUserRequest toRepresentation(NewIdentity identity) {
        return new CreateUserRequest(
                identity.username(),
                identity.email(),
                true,
                true,
                List.of(),
                List.of(new CreateUserRequest.Credential(PASSWORD, identity.password(), false))
        );
    }

    private AuthTokens toAuthTokens(KeycloakTokenResponse token) {
        return new AuthTokens(
                token.accessToken(),
                token.refreshToken(),
                token.expiresIn(),
                token.refreshExpiresIn(),
                token.tokenType()
        );
    }

    private String extractId(URI location) {
        String path = location.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private record CreateUserRequest(
            String username,
            String email,
            boolean enabled,
            boolean emailVerified,
            List<String> requiredActions,
            List<Credential> credentials
    ) {
        record Credential(String type, String value, boolean temporary) {
        }
    }
}
