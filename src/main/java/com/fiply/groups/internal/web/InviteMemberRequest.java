package com.fiply.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

@Schema(description = "Who to invite to the group.")
record InviteMemberRequest(
        @NotNull(message = "userId is required")
        @Schema(description = "The player to invite") UUID userId
) {
}
