package com.fiply.petitions.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "The token from a link in the confirmation email.")
record LinkTokenRequest(
        @Schema(description = "Value of the confirm or withdraw query parameter of the link")
        @NotBlank(message = "token cannot be null")
        @Size(max = 100, message = "token must be at most 100 characters")
        String token
) {
}
