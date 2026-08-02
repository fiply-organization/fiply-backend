package com.typer.users.internal.web.dto;

import com.typer.users.internal.identity.AuthTokens;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Tokens issued by the backend.")
public record TokenResponse(
        @Schema(description = "JWT access token; send as 'Authorization: Bearer <token>'")
        String accessToken,
        @Schema(description = "Opaque refresh token for /api/auth/refresh. Null when the client asked "
                + "for cookie transport, in which case it travels as an HttpOnly cookie instead and never "
                + "reaches JavaScript")
        String refreshToken,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Refresh token lifetime in seconds")
        long refreshExpiresIn,
        @Schema(description = "Token type", example = "Bearer")
        String tokenType
) {

    public static TokenResponse inCookie(AuthTokens tokens) {
        return new TokenResponse(
                tokens.accessToken(),
                null,
                tokens.expiresIn(),
                tokens.refreshExpiresIn(),
                tokens.tokenType()
        );
    }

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
