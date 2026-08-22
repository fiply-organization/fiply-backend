package com.typer.users.internal.web.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@Schema(description = "Change the public nickname.")
public record ChangeLoginRequest(
        @Schema(description = "3-20 characters, letters, digits and underscore", example = "patryk")
        @NotBlank(message = "login cannot be null")
        @Pattern(regexp = "[a-zA-Z0-9_]{3,20}",
                message = "login must be 3-20 characters of letters, digits or underscore")
        String login
) {
}
