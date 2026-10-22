package com.fiply.groups;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "One of the few members a group card shows as an avatar.")
public record GroupMemberPreview(
        UUID userId,
        String login,
        @Schema(description = "Avatar, null when the player has none and the card falls back to "
                + "an initial taken from the login") Avatar avatar
) {
}
