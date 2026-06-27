package com.typer.football.internal.client.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "apifootball")
public record ApiFootballProperties(
        String key,
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout
) {

    public ApiFootballProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "https://v3.football.api-sports.io";
        }
        if (connectTimeout == null) {
            connectTimeout = Duration.ofSeconds(5);
        }
        if (readTimeout == null) {
            readTimeout = Duration.ofSeconds(15);
        }
    }

    public boolean hasKey() {
        return key != null && !key.isBlank();
    }
}
