package com.fiply.users.internal;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

@Schema(description = "Who a player is, for a profile opened without a row to read the name from, such as "
        + "from a shared link.")
public record PlayerCard(
        @Schema(description = "Player id") UUID id,
        @Schema(description = "Public nickname", example = "patryk") String login,
        @Schema(description = "Avatar, null until the player picks one") @Nullable Avatar avatar
) {
}
