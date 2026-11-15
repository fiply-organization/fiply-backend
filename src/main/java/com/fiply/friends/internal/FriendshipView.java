package com.fiply.friends.internal;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "Where the signed-in player stands with one other player.")
public record FriendshipView(
        UUID userId,
        @Nullable String login,
        @Schema(description = "Avatar, null when the player has none") @Nullable Avatar avatar,
        @Schema(description = "NONE, INVITED_BY_ME (my invitation waits for them), INVITED_ME (theirs waits for me) "
                + "or FRIENDS") FriendshipState state,
        @Schema(description = "When the two became friends, or when the waiting invitation was sent; null with "
                + "NONE") @Nullable OffsetDateTime since
) {
}
