package com.typer.users.internal.web.dto;

import com.typer.users.internal.identity.AuthTokens;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "OAuth2 tokens issued by Keycloak.")
public record TokenResponse(
        @Schema(description = "JWT access token; send as 'Authorization: Bearer <token>'")
        String accessToken,
        @Schema(description = "Refresh token for /api/auth/refresh")
        String refreshToken,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Refresh token lifetime in seconds")
        long refreshExpiresIn,
        @Schema(description = "Token type", example = "Bearer")
        String tokenType
) {

    public static TokenResponse from(AuthTokens tokens) {
        return new TokenResponse(
                tokens.accessToken(),
                tokens.refreshToken(),
                tokens.expiresIn(),
                tokens.refreshExpiresIn(),
                tokens.tokenType()
        );
    }
}
