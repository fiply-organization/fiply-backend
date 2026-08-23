package com.typer.users.internal.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app.oauth")
public record OAuthClientProperties(ClientIds google, ClientIds apple) {

    public record ClientIds(List<String> clientIds) {

        public List<String> valuesOrEmpty() {
            return clientIds == null ? List.of() : clientIds;
        }
    }

    public List<String> googleClientIds() {
        return google == null ? List.of() : google.valuesOrEmpty();
    }

    public List<String> appleClientIds() {
        return apple == null ? List.of() : apple.valuesOrEmpty();
    }
}
