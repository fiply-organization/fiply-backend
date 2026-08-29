package com.typer.users.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "Which avatar to wear, by id from GET /api/avatars.")
record ChangeAvatarRequest(
        @NotBlank(message = "avatar is required")
        @Schema(example = "fox")
        String avatar
) {
}
