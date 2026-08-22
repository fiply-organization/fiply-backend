package com.typer.users.internal.identity;

public record AuthTokens(
        String accessToken,
        String refreshToken,
        long expiresIn,
        long refreshExpiresIn,
        String tokenType
) {
}
