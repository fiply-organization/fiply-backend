package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "Groups in numbers.")
public record AdminGroupStats(
        long groups,
        long createdLast7Days,
        long createdLast30Days,
        @Schema(description = "Average players per group, two decimals", example = "3.25") BigDecimal averageMembers,
        @Schema(description = "Groups at their member limit") long full,
        @Schema(description = "Groups with a single player, the owner") long solo,
        @Schema(description = "Groups playing no competition right now") long withoutCompetition,
        @Schema(description = "Players in at least one group") long playersInGroups,
        @Schema(description = "The competitions most groups play now, most first, at most ten")
        List<Competition> topCompetitions
) {

    @Schema(name = "AdminGroupCompetition")
    public record Competition(long leagueApiId, long groups) {
    }
}
