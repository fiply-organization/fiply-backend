package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Login credentials.")
public record LoginRequest(
        @Schema(description = "Login or email", example = "jan")
        @NotBlank String usernameOrEmail,
        @Schema(description = "Password", example = "Haslo12345")
        @NotBlank String password
) {
}
