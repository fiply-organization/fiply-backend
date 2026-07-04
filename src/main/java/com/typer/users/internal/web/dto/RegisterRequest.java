package com.typer.users.internal.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;


public record RegisterRequest(
        @NotBlank(message = "email cannot be null")
        @Email(message = "invalid email")
        String email,

        @NotBlank(message = "login cannot be null")
        @Size(min = 3, max = 50, message = "login must be between 3 and 50 characters")
        String login,

        @NotBlank(message = "password cannot bo null")
        @Size(min = 8, max = 100)
        String password
) {
}
