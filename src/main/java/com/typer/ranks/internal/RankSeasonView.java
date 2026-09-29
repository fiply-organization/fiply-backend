package com.typer.ranks.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

@Schema(description = "A rank season. Autumn runs from 1 August to 31 December, spring from 1 January to "
        + "30 June, stretched when a World Cup-type tournament runs into July; the rest of July is the break. "
        + "Every season starts from scratch.")
public record RankSeasonView(
        @Schema(description = "Stable id, e.g. 2026-AUTUMN") String key,
        @Schema(description = "AUTUMN or SPRING; the app names it (\"Sezon jesienny 2026\")") String kind,
        @Schema(description = "Calendar year the season is named after", example = "2026") int year,
        LocalDate startsOn,
        @Schema(description = "Last day of the season, inclusive, for labels") LocalDate endsOn,
        @Schema(description = "The moment the season ends, midnight Warsaw time after endsOn, for counting down; "
                + "still sent after the season is over", example = "2027-01-01T00:00:00+01:00")
        OffsetDateTime endsAt,
        @Schema(description = "False once the season is over, during the break and for past seasons")
        boolean running
) {

    static RankSeasonView of(RankSeason season, boolean running, ZoneId zone) {
        return new RankSeasonView(season.key(), season.kind().name(), season.year(), season.startsOn(),
                season.lastDay(), season.endsExclusive().atStartOfDay(zone).toOffsetDateTime(), running);
    }
}
