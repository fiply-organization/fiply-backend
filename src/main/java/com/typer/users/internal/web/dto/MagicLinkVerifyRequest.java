package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Exchange a magic-link token for tokens.")
public record MagicLinkVerifyRequest(
        @Schema(description = "Single-use token from the magic-link email")
        @NotBlank(message = "token cannot be null")
        String token
) {
}
