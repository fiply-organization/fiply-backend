package com.typer.users.internal.identity.keycloak;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Slf4j
@Configuration
@EnableConfigurationProperties(KeycloakProperties.class)
class KeycloakClientConfig {

    @Bean
    RestClient keycloakRestClient(KeycloakProperties properties) {
        if (properties.clientSecret() == null || properties.clientSecret().isBlank()) {
            log.warn("Keycloak client secret is not set — registration/login will fail until KEYCLOAK_CLIENT_SECRET is provided");
        }
        return RestClient.builder()
                .baseUrl(properties.serverUrl())
                .build();
    }
}
