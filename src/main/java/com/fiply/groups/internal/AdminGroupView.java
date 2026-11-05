package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "A group as the back office sees it, without being in it.")
public record AdminGroupView(
        UUID id,
        String name,
        String inviteCode,
        OffsetDateTime createdAt,
        List<GroupDetail.Member> members,
        @Schema(description = "apiIds of the competitions whose season the group plays now") List<Long> leagueApiIds,
        @Schema(description = "apiIds of the tracked competitions being played right now") List<Long> leaguesInPlay,
        List<GroupDetail.TrackedSeason> seasons,
        int memberLimit,
        int competitionLimit
) {
}
