package com.fiply.users.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Which language the emails this server sends should be written in.")
record ChangeLanguageRequest(
        @NotBlank(message = "language is required")
        @Schema(example = "PL", allowableValues = {"EN", "PL"})
        String language
) {
}
