package com.fiply.groups.internal;

import com.fiply.groups.GroupMemberPreview;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

@Schema(description = "The group an invite code leads to, as shown before joining it.")
public record GroupInvitation(
        @Schema(description = "Group id, for opening the group straight away when the caller is already in it")
        UUID groupId,
        String name,
        @Schema(description = "How many players are in the group, owner included") long memberCount,
        @Schema(description = "The most players the group may have, its own limit when it has one; "
                + "null would mean no limit") @Nullable Integer memberLimit,
        @Schema(description = "The first few members by join date, oldest first, the same as "
                + "GroupInfo.memberPreview. Never more than three; memberCount is the whole group")
        List<GroupMemberPreview> memberPreview,
        @Schema(description = "Who shared the link, from its \"from\" token (GroupDetail.shareToken). Null when "
                + "the link has no token, or its owner is no longer in the group")
        @Nullable GroupMemberPreview invitedBy,
        @Schema(description = "apiIds of the competitions whose season the group is playing now, finished "
                + "seasons excluded; the same list as GroupDetail.leagueApiIds") List<Long> leagueApiIds,
        @Schema(description = "True when the caller is already in the group, so the app can open it instead "
                + "of asking them to join")
        boolean alreadyMember,
        @Schema(description = "True when the group has reached its member limit, so POST /join would be "
                + "refused with 409 GROUP_FULL; false for a caller who is already in it")
        boolean full
) {
}
