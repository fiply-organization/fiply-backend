package com.fiply.groups.internal;

import com.fiply.groups.internal.domain.MemberRole;
import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "A group seen from the inside: who plays in it and which competitions it tracks. "
        + "Only its own members may read it.")
public record GroupDetail(
        UUID id,
        String name,
        @Schema(description = "apiIds of the competitions whose season the group is playing now, finished "
                + "seasons excluded; this is the list PUT /api/groups/{groupId} replaces") List<Long> leagueApiIds,
        @Schema(description = "True when the caller owns the group and may change it") boolean iAmOwner,
        @Schema(description = "The code that lets somebody in. Any member can pass it on; the owner can "
                + "rotate it, and removing a member rotates it automatically. Eight characters with no separator, "
                + "from an alphabet without look-alikes", example = "7X3K9QMF")
        String inviteCode,
        @Schema(description = "The caller's own token for an invitation link, /join/{inviteCode}?from={shareToken}, "
                + "so whoever opens it sees who invited them. It stops working once the caller leaves the group",
                example = "K7MQ2XW9PRTA")
        String shareToken,
        List<Member> members,
        @Schema(description = "apiIds of the tracked competitions being played right now, from the first "
                + "kickoff of their season to the end of its last match. None of them may leave the group "
                + "while it is played")
        List<Long> leaguesInPlay,
        @Schema(description = "False while any tracked competition is being played: nobody can be removed "
                + "from the group then, so the owner's remove action should be switched off")
        boolean membersRemovable,
        @Schema(description = "Every season the group has tracked: the active ones first, then the finished "
                + "ones, newest first. A finished season stays for good with its frozen final standing "
                + "(GET /api/leaderboard?groupId=&leagueApiId=&season=); the next season of a competition is "
                + "never added by itself")
        List<TrackedSeason> seasons,
        @Schema(description = "How many players the group may have, owner included. Null means no limit; "
                + "every group has one today", example = "10")
        @Nullable Integer memberLimit,
        @Schema(description = "How many competitions the group may play at a time, whatever the sport; "
                + "finished seasons do not count. Null means no limit; every group has one today", example = "3")
        @Nullable Integer competitionLimit
) {

    @Schema(description = "One member of the group.")
    public record Member(
            UUID userId,
            @Nullable String login,
            @Schema(description = "Avatar, null when the player has none") @Nullable Avatar avatar,
            @Schema(description = "OWNER or MEMBER; there is at most one owner") MemberRole role,
            OffsetDateTime joinedAt
    ) {
    }

    @Schema(name = "GroupTrackedSeason", description = "One competition season the group tracks or tracked.")
    public record TrackedSeason(
            @Schema(description = "Competition apiId") long leagueApiId,
            @Schema(description = "Season year as the provider keys it", example = "2025") int seasonYear,
            @Schema(description = "Season as people say it", example = "25/26") @Nullable String label,
            @Schema(description = "When the group started tracking this season. Only matches kicking off from "
                    + "then on count in the group's standings, and season-long picks only on markets that were "
                    + "still open then") OffsetDateTime countedFrom,
            @Schema(description = "UPCOMING (not kicked off, can still be dropped), IN_PLAY (cannot be "
                    + "dropped) or FINISHED (frozen, never dropped)") SeasonStatus status
    ) {
    }

    public enum SeasonStatus {
        UPCOMING,
        IN_PLAY,
        FINISHED
    }
}
