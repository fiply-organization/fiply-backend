package com.typer.users.internal.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String issuer,
        Duration accessTtl,
        Duration refreshTtl,
        Duration magicLinkTtl,
        String magicLinkBaseUrl,
        String mailFrom,
        String rsaPrivateKey
) {
}
