package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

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
        @Nullable Integer goalsHome,
        @Nullable Integer goalsAway,
        @Schema(description = "Shoot-out score, null unless this leg went to penalties") @Nullable Integer penaltyHome,
        @Nullable Integer penaltyAway,
        @Schema(description = "Minute of the match while it is in play, null otherwise. The bracket is "
                + "cached like the rest of the catalog, so it can trail the match screen by a minute or two")
        @Nullable Integer liveMinute,
        @Schema(description = "Added time on top of liveMinute, so a card prints 45+2'; null when none is "
                + "being played or the match is not live") @Nullable Integer liveExtraMinute
) {
}
