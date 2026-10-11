package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Which days of a month have anything to show, so the calendar can grey out the rest.")
public record FixtureDays(
        @Schema(description = "Requested month, ISO-8601", example = "2026-08") String month,
        @Schema(description = "Days with at least one fixture matching the filter, ascending. Dates are "
                + "calendar days in the requested zone, not UTC, so they line up with the match list")
        List<LocalDate> days,
        @Schema(description = "The same days, ascending, each saying which kind of competition it has "
                + "fixtures in, for the calendar's two dots")
        List<DayMarker> markers
) {

    @Schema(description = "One day of the calendar and where its fixtures are played.")
    public record DayMarker(
            LocalDate date,
            @Schema(description = "At least one fixture is in a competition an active season of one of the "
                    + "caller's groups follows")
            boolean inMyGroups,
            @Schema(description = "At least one fixture is in a competition none of the caller's groups follows")
            boolean elsewhere
    ) {
    }
}
