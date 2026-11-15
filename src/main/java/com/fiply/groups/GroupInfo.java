package com.fiply.groups;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

@Schema(description = "A group the user belongs to, with the competitions it tracks.")
public record GroupInfo(
        UUID id,
        String name,
        @Schema(description = "apiIds of the competitions whose season this group is playing now, finished "
                + "seasons excluded; drives the \"competitions assigned to groups\" section of the catalog")
        List<Long> leagueApiIds,
        @Schema(description = "True when the signed-in player owns this group. An owner with other players "
                + "in the group hands it over before leaving it or deleting the account; alone, leaving takes "
                + "the group with them") boolean owner,
        @Schema(description = "How many players are in the group, counting the one asking") int memberCount,
        @Schema(description = "The first few members by join date, oldest first, so the avatars on a card "
                + "keep the same order between refreshes. Never more than three; memberCount is the whole "
                + "group") List<GroupMemberPreview> memberPreview,
        @Schema(description = "Where the signed-in player stands inside this group, 1-based, on the group's "
                + "active seasons and counted the same way as GET /api/leaderboard?groupId= so the card and "
                + "the standing never disagree. Null while nobody in the group has scored a point in them: a "
                + "group that has not started has no standing to show")
        @Nullable Integer myRank
) {
}
