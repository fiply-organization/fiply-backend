package com.fiply.friends.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "The code behind the player's personal invitation link.")
public record FriendLinkView(
        @Schema(description = "Eight characters without separators; whoever opens a link carrying it becomes "
                + "the player's friend straight away", example = "7X3K9QMF") String code
) {
}
