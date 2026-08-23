package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Which days of a month have anything to show, so the calendar can grey out the rest.")
public record FixtureDays(
        @Schema(description = "Requested month, ISO-8601", example = "2026-08") String month,
        @Schema(description = "Days with at least one fixture matching the filter, ascending. Dates are "
                + "calendar days in the app display zone, not UTC, so they line up with the match list")
        List<LocalDate> days
) {
}
