package com.fiply.users.internal.web.dto;

import com.fiply.users.internal.identity.AuthTokens;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "Tokens issued by the backend.")
public record TokenResponse(
        @Schema(description = "JWT access token; send as 'Authorization: Bearer <token>'")
        String accessToken,
        @Schema(description = "Opaque refresh token for /api/auth/refresh. Null when the client asked "
                + "for cookie transport, in which case it travels as an HttpOnly cookie instead and never "
                + "reaches JavaScript")
        @Nullable String refreshToken,
        @Schema(description = "Access token lifetime in seconds")
        long expiresIn,
        @Schema(description = "Refresh token lifetime in seconds")
        long refreshExpiresIn,
        @Schema(description = "Token type", example = "Bearer")
        String tokenType,
        @Schema(description = "True when this sign-in created the account. The nickname is generated from "
                + "the email address, so it is never empty and the client cannot tell a fresh account apart "
                + "any other way. Always false when refreshing.")
        boolean newUser
) {

    public static TokenResponse inCookie(AuthTokens tokens, boolean newUser) {
        return new TokenResponse(
                tokens.accessToken(),
                null,
                tokens.expiresIn(),
                tokens.refreshExpiresIn(),
                tokens.tokenType(),
                newUser
        );
    }

    public static TokenResponse from(AuthTokens tokens, boolean newUser) {
        return new TokenResponse(
                tokens.accessToken(),
                tokens.refreshToken(),
                tokens.expiresIn(),
                tokens.refreshExpiresIn(),
                tokens.tokenType(),
                newUser
        );
    }
}
