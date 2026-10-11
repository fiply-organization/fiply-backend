package com.fiply.users.internal.identity;

public record AuthTokens(
        String accessToken,
        String refreshToken,
        long expiresIn,
        long refreshExpiresIn,
        String tokenType
) {
}
