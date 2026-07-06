package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "New account registration payload.")
public record RegisterRequest(
        @Schema(description = "Email address", example = "jan@example.com")
        @NotBlank(message = "email cannot be null")
        @Email(message = "invalid email")
        String email,

        @Schema(description = "Login, 3-50 characters", example = "jan")
        @NotBlank(message = "login cannot be null")
        @Size(min = 3, max = 50, message = "login must be between 3 and 50 characters")
        String login,

        @Schema(description = "Password, 8-100 characters", example = "Haslo12345")
        @NotBlank(message = "password cannot bo null")
        @Size(min = 8, max = 100)
        String password
) {
}
