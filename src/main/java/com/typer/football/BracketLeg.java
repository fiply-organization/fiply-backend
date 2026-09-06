package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "One match of a tie. Home and away are this match's own, which is why they carry ids: "
        + "in a two-legged tie the second leg is played the other way round, and a client linking to the "
        + "match screen has to know which way it was.")
public record BracketLeg(
        @Schema(description = "Fixture apiId, the same id the match screen takes") long fixtureId,
        long homeTeamApiId,
        long awayTeamApiId,
        OffsetDateTime kickoffTime,
        FixtureStatus status,
        @Schema(description = "Goals as played, extra time included. Null before the match has a score")
        Integer goalsHome,
        Integer goalsAway,
        @Schema(description = "Shoot-out score, null unless this leg went to penalties") Integer penaltyHome,
        Integer penaltyAway
) {
}
