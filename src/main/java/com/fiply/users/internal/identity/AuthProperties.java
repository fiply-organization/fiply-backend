package com.fiply.users.internal.identity;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(
        String issuer,
        Duration accessTtl,
        Duration refreshTtl,
        Duration refreshReuseGrace,
        Duration emailCodeTtl,
        Duration emailChangeTtl,
        String mailFrom,
        String rsaPrivateKey,
        CodeSends codeSends,
        Cookie cookie
) {

    public record CodeSends(int max, Duration window, Duration spacing) {
    }

    public record Cookie(boolean secure, String sameSite) {
    }
}
