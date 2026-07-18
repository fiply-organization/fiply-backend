package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Request a magic-link sign-in email.")
public record MagicLinkStartRequest(
        @Schema(description = "Email address to send the sign-in link to", example = "jan@example.com")
        @NotBlank(message = "email cannot be null")
        @Email(message = "invalid email")
        String email
) {
}
