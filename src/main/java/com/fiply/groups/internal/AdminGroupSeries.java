package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Groups over a chosen range of days, counted in the site's display zone, plus how big the "
        + "groups are today.")
public record AdminGroupSeries(
        @Schema(description = "First day of the range") LocalDate from,
        @Schema(description = "Last day of the range, today at the latest") LocalDate to,
        @Schema(description = "Groups that exist now and were created before the range: the start of the running "
                + "total") long groupsBefore,
        @Schema(description = "One entry per day of the range, oldest first, quiet days included") List<Day> days,
        @Schema(description = "Groups per number of members, smallest first") List<Size> sizes
) {

    @Schema(name = "AdminGroupSeriesDay")
    public record Day(
            LocalDate day,
            @Schema(description = "Groups created that day that still exist") long created,
            @Schema(description = "Players who joined a group that day, owners creating it not counted") long joins
    ) {
    }

    @Schema(name = "AdminGroupSize")
    public record Size(
            @Schema(description = "Members, e.g. 1, 2-3, 4-5, 6-10, 11+", example = "2-3") String members,
            long groups
    ) {
    }
}
