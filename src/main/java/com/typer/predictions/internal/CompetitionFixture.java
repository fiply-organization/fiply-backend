package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "A match card for a competition list, with the user's prediction summary.")
public record CompetitionFixture(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "Competition apiId") long competitionId,
        TeamCard home,
        TeamCard away,
        OffsetDateTime kickoffTime,
        @Schema(description = "Predictions lock at this time (equal to kickoff)") OffsetDateTime lockTime,
        @Schema(description = "scheduled | live | finished | postponed | cancelled") String status,
        @Schema(description = "Live minute when in play, otherwise null") Integer liveMinute,
        @Schema(description = "Current/final score, null before kickoff") Score score,
        @Schema(description = "The user's prediction summary, null if none placed") Summary prediction
) {

    @Schema(description = "Team card: id, name, short code, crest.")
    public record TeamCard(
            long id,
            String name,
            @Schema(description = "Short code shown on match cards", example = "FCB") String code,
            String crest
    ) {
    }

    @Schema(description = "Score line.")
    public record Score(Integer home, Integer away) {
    }

    @Schema(name = "MatchPredictionSummary", description = "Compact prediction summary.")
    public record Summary(int betsPlaced, int betsTotal, String exactScoreLabel, boolean resolved, Integer points) {
    }
}
