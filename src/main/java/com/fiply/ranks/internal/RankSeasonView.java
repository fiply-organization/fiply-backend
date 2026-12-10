package com.fiply.ranks.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;

@Schema(description = "One act of a rank season. From 2027 a season is a calendar year in two acts: act 1 runs from "
        + "1 January to mid-June, act 2 from the day of the first match of the new Ekstraklasa season to 20 December; "
        + "there is a break between the acts and another before the next season. Act 2 starts two divisions below "
        + "where act 1 ended, a new season starts from scratch. Up to 2026 the halves were spring and autumn, sent "
        + "as act 1 and act 2 of their year.")
public record RankSeasonView(
        @Schema(description = "Stable id, e.g. 2027-SPRING") String key,
        @Schema(description = "SPRING for act 1, AUTUMN for act 2; kept for older builds, name the act from year and "
                + "act instead", deprecated = true) String kind,
        @Schema(description = "Calendar year of the season", example = "2027") int year,
        @Schema(description = "1 or 2: which act of the season this is (\"Sezon 2027 · Akt I\")", example = "1")
        int act,
        @Schema(description = "First day of the act") LocalDate startsOn,
        @Schema(description = "Last day of the act, inclusive, for labels") LocalDate endsOn,
        @Schema(description = "The moment the act ends, midnight Warsaw time after endsOn, for counting down; "
                + "still sent after the act is over", example = "2027-06-14T00:00:00+02:00")
        OffsetDateTime endsAt,
        @Schema(description = "False once the act is over, during a break and for past acts")
        boolean running
) {

    static RankSeasonView of(RankSeason season, boolean running, ZoneId zone) {
        return new RankSeasonView(season.key(), season.kind().name(), season.year(), season.act(), season.startsOn(),
                season.lastDay(), season.endsExclusive().atStartOfDay(zone).toOffsetDateTime(), running);
    }
}
