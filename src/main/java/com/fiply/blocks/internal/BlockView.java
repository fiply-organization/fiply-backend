package com.fiply.blocks.internal;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "A player the signed-in player has blocked.")
public record BlockView(
        UUID userId,
        @Schema(description = "Nickname, null when the account is gone") @Nullable String login,
        @Schema(description = "Avatar, null when the player has none") @Nullable Avatar avatar,
        @Schema(description = "When the player was first blocked; blocking again does not move it")
        OffsetDateTime blockedAt
) {
}
