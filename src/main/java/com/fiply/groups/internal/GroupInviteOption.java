package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

@Schema(description = "One of the caller's groups, as seen when inviting a particular player to it.")
public record GroupInviteOption(
        UUID groupId,
        String name,
        @Schema(description = "How many players are in the group, owner included") long memberCount,
        @Schema(description = "The most players the group may have; null would mean no limit") @Nullable Integer memberLimit,
        @Schema(description = "True when the group has no room left, so an invitation would be refused with "
                + "409 GROUP_FULL") boolean full,
        @Schema(description = "Where the player stands towards this group: MEMBER is already in it, INVITED "
                + "already has an invitation to it from anybody in the group, INVITABLE has neither")
        State state
) {

    public enum State {
        MEMBER,
        INVITED,
        INVITABLE
    }
}
