package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "The competition's current season: which year it is, when it starts and what shape "
        + "its table has, which is what decides the season-long markets it can offer.")
public record SeasonInfo(
        @Schema(description = "Competition apiId") long leagueApiId,
        int year,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String label,
        @Schema(description = "When the season starts, which is when season-long picks close. Taken from "
                + "the season's own start date, not from the fixtures we happen to have synced")
        OffsetDateTime startsAt,
        @Schema(description = "True when the season is played in one table, so first place means something. "
                + "False for a group stage, where rank restarts in every group. The provider labels every "
                + "table with a group name, including a plain league's single table, so this counts distinct "
                + "labels rather than looking for their absence. Before the table is published we have no "
                + "rows to count and fall back to the competition type")
        boolean singleTable,
        @Schema(description = "True when the table has a relegation zone. A competition can have one table "
                + "and still relegate nobody, which is what a European league phase looks like")
        boolean relegationZone,
        @Schema(description = "True when the provider calls this competition a cup, so it is decided in a "
                + "final rather than on points")
        boolean knockout,
        @Schema(description = "True when this competition ends in a final, whether or not the bracket has "
                + "been drawn yet. A cup gets it from the provider's own type; the European competitions "
                + "get it from configuration, because the provider calls the Champions League a League and "
                + "would leave it indistinguishable from a domestic table all autumn. Read this, not "
                + "knockout, to decide whether RUNNER_UP means the losing finalist or the second row of "
                + "the table")
        boolean decidedByFinal,
        @Schema(description = "Only for a competition with a league phase: its first kickoff, which is when "
                + "the table and player markets close, rather than the first qualifier weeks before it. Null "
                + "until the league phase is drawn, and for every other competition")
        OffsetDateTime leaguePhaseStartsAt,
        @Schema(description = "Only for a competition with a league phase: the first kickoff of the last "
                + "sixteen, which is when the two markets a final settles close. Null until it is drawn")
        OffsetDateTime bracketStartsAt,
        @Schema(description = "Only for a competition with a league phase: true once the knockout play-offs "
                + "that follow the league phase are all played, or the last sixteen is drawn. The two markets "
                + "a final settles open only then, when it is known who is still in")
        boolean playOffsOver
) {

    public boolean leaguePhase() {
        return decidedByFinal && singleTable && !knockout;
    }
}
