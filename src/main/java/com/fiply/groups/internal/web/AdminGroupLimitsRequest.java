package com.fiply.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;

@Schema(description = "A group's own limits. A null field puts the standard limit back for that one.")
record AdminGroupLimitsRequest(
        @Min(value = 1, message = "memberLimit must be at least 1")
        @Max(value = 1000, message = "memberLimit must be at most 1000")
        @Schema(description = "Most players the group may have, owner included; null for the standard limit",
                example = "25") @Nullable Integer memberLimit,
        @Min(value = 1, message = "competitionLimit must be at least 1")
        @Max(value = 100, message = "competitionLimit must be at most 100")
        @Schema(description = "Most competitions the group may play at a time; null for the standard limit",
                example = "5") @Nullable Integer competitionLimit
) {
}
