package com.typer.groups.internal;

import com.typer.groups.internal.domain.MemberRole;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "A group seen from the inside: who plays in it and which competitions it tracks. "
        + "Only its own members may read it.")
public record GroupDetail(
        UUID id,
        String name,
        @Schema(description = "apiIds of the competitions this group tracks") List<Long> leagueApiIds,
        @Schema(description = "True when the caller owns the group and may change it") boolean iAmOwner,
        @Schema(description = "The code that lets somebody in. Any member can pass it on; the owner can "
                + "rotate it, and removing a member rotates it automatically", example = "7X3K-9QMF")
        String inviteCode,
        List<Member> members
) {

    @Schema(description = "One member of the group.")
    public record Member(
            UUID userId,
            String login,
            @Schema(description = "Avatar URL, null when the player has none") String avatar,
            @Schema(description = "OWNER or MEMBER; there is at most one owner") MemberRole role,
            OffsetDateTime joinedAt
    ) {
    }
}
