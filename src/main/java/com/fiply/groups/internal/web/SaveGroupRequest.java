package com.fiply.groups.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Group name and the competitions it tracks.")
record SaveGroupRequest(
        @NotBlank(message = "name is required")
        @Size(max = 120, message = "name is at most 120 characters")
        String name,
        @Schema(description = "apiIds of the competitions to play; the group tracks each one's current season. "
                + "The list replaces the active ones: a missing competition leaves the group unless its season "
                + "is being played (409), a new one joins with its current season. Finished seasons are not in "
                + "the list and always stay. At most GroupDetail.competitionLimit of them")
        List<Long> leagueApiIds
) {
}
