package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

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
        @Schema(description = "The member limit in force: the group's own when an admin set one, the standard "
                + "one otherwise") int memberLimit,
        @Schema(description = "The competition limit in force, read the same way") int competitionLimit,
        @Schema(description = "The member limit an admin set for this group; null when the standard one applies")
        @Nullable Integer memberLimitOverride,
        @Schema(description = "The competition limit an admin set for this group; null when the standard one "
                + "applies") @Nullable Integer competitionLimitOverride
) {
}
