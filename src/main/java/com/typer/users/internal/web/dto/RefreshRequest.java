package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Token refresh payload.")
public record RefreshRequest(
        @Schema(description = "A valid refresh token previously issued by a login endpoint. Omit it when "
                + "the client uses cookie transport, where the token arrives in the HttpOnly cookie")
        String refreshToken
) {
}
