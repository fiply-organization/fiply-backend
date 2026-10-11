package com.fiply.friends.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Invitations still waiting for an answer, newest first.")
public record FriendInvitations(
        @Schema(description = "Sent to me, each with state INVITED_ME") List<FriendshipView> received,
        @Schema(description = "Sent by me, each with state INVITED_BY_ME") List<FriendshipView> sent
) {
}
