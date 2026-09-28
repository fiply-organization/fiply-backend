package com.typer.friends.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "The code from somebody's personal invitation link. Case, spaces and a dash do not matter.")
record FriendLinkRequest(
        @NotBlank(message = "code is required")
        @Schema(example = "7X3K9QMF")
        String code
) {
}
