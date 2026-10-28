package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "The group an invite code leads to, as shown before joining it.")
public record GroupInvitation(
        @Schema(description = "Group id, for opening the group straight away when the caller is already in it")
        UUID groupId,
        String name,
        @Schema(description = "How many players are in the group, owner included") long memberCount,
        @Schema(description = "apiIds of the competitions whose season the group is playing now, finished "
                + "seasons excluded; the same list as GroupDetail.leagueApiIds") List<Long> leagueApiIds,
        @Schema(description = "True when the caller is already in the group, so the app can open it instead "
                + "of asking them to join")
        boolean alreadyMember
) {
}
