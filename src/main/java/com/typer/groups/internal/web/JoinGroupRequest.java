package com.typer.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "The invite code somebody shared with you. Case and surrounding spaces do not matter.")
record JoinGroupRequest(
        @NotBlank(message = "code is required")
        @Schema(example = "7X3K-9QMF")
        String code
) {
}
