package com.fiply.friends.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "The nickname of the player to invite. Case and surrounding spaces do not matter.")
record FriendLoginRequest(
        @NotBlank(message = "login is required")
        @Schema(example = "karol")
        String login
) {
}
