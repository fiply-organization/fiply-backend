package com.fiply.groups.internal;

import com.fiply.groups.GroupMemberPreview;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "An invitation to a group waiting for the caller to accept or decline it.")
public record WaitingGroupInvitation(
        UUID groupId,
        String name,
        @Schema(description = "How many players are in the group, owner included") long memberCount,
        @Schema(description = "The most players the group may have; null would mean no limit") @Nullable Integer memberLimit,
        @Schema(description = "True when the group has no room left, so accepting would be refused with "
                + "409 GROUP_FULL until somebody leaves") boolean full,
        @Schema(description = "The first few members by join date, oldest first, the same as "
                + "GroupInfo.memberPreview. Never more than three; memberCount is the whole group")
        List<GroupMemberPreview> memberPreview,
        @Schema(description = "Who sent the invitation. They may have left the group since; login and avatar "
                + "are then still theirs")
        GroupMemberPreview invitedBy,
        @Schema(description = "apiIds of the competitions whose season the group is playing now, finished "
                + "seasons excluded; the same list as GroupDetail.leagueApiIds") List<Long> leagueApiIds,
        OffsetDateTime invitedAt
) {
}
