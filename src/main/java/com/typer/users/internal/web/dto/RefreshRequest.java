package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Token refresh payload.")
public record RefreshRequest(
        @Schema(description = "A valid refresh token previously issued by /login or /register")
        @NotBlank String refreshToken
) {
}
