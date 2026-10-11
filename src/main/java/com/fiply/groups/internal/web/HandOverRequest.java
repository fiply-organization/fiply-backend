package com.fiply.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Who takes the group over.")
record HandOverRequest(
        @NotNull(message = "userId is required")
        @Schema(description = "A player who is already a member of this group") UUID userId
) {
}
