package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "The limits the caller plays under, so the app does not hard-code them. A null limit means "
        + "there is none; every player has all of them today.")
public record GroupLimitsView(
        @Schema(description = "How many players a group may have, owner included; joining a full group is "
                + "refused with 409 GROUP_FULL", example = "10")
        @Nullable Integer memberLimit,
        @Schema(description = "How many competitions a group may play at a time, whatever the sport; finished "
                + "seasons do not count. More is refused with 409 COMPETITION_LIMIT_REACHED", example = "3")
        @Nullable Integer competitionLimit,
        @Schema(description = "How many groups the caller may create. A group counts for as long as it exists, "
                + "also after its ownership was handed over; owning more by taking groups over is fine. "
                + "Creating more is refused with 409 GROUP_CREATION_LIMIT_REACHED", example = "1")
        @Nullable Integer createdGroupLimit,
        @Schema(description = "How many of the groups the caller created still exist", example = "0")
        long createdGroups,
        @Schema(description = "False when POST /api/groups would be refused with GROUP_CREATION_LIMIT_REACHED")
        boolean canCreateGroup,
        @Schema(description = "How many wrong invite codes in a row (POST /join and GET /by-code together) lock "
                + "the code entry; a code that finds a group starts the count again", example = "10")
        @Nullable Integer wrongCodeLimit,
        @Schema(description = "How long the code entry stays locked after the last wrong code; while locked "
                + "both answer 429 TOO_MANY_WRONG_CODES with Retry-After", example = "900")
        long wrongCodeLockSeconds,
        @Schema(description = "How many groups the caller may be in at once, the created one included; joining or "
                + "creating one more is refused with 409 GROUP_LIMIT_REACHED", example = "20")
        @Nullable Integer joinedGroupLimit
) {
}
