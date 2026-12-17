package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "One bet of a player exactly as stored: a match bet or a season-long pick, with what was "
        + "picked named for reading.")
public record AdminPlayerBet(
        UUID id,
        @Schema(description = "MATCH or SEASON") String scope,
        @Schema(description = "Competition apiId of the match or of the season pick") long leagueApiId,
        @Schema(description = "Match apiId; null for a season pick") @Nullable Long fixtureApiId,
        @Schema(description = "Home team; null for a season pick or a match missing from the catalogue")
        @Nullable String home,
        @Nullable String away,
        @Schema(description = "Kickoff; null for a season pick") @Nullable OffsetDateTime kickoffAt,
        @Schema(description = "UPCOMING, LIVE, FINISHED, ABANDONED, CANCELLED or POSTPONED; null for a season pick")
        @Nullable String fixtureState,
        @Schema(description = "Goals after 90 minutes; null until known") @Nullable Integer goalsHome,
        @Nullable Integer goalsAway,
        @Schema(description = "Season year of a season pick") @Nullable Integer seasonYear,
        @Schema(description = "EXACT_SCORE, SCORER, ASSIST or CARDS; null for a season pick") @Nullable String betType,
        @Schema(description = "The season market; null for a match bet") @Nullable String marketType,
        @Schema(description = "What was picked: a score such as 2:1, a player or team name, a cards bucket",
                example = "2:1") String pick,
        @Schema(description = "The odd at the moment of the bet, when there was one") @Nullable BigDecimal odd,
        @Schema(description = "PENDING, WON, LOST or VOID") String result,
        @Schema(description = "EXACT_HIT, WINNER_HIT, HIT, MISS or VOID once settled") @Nullable String outcome,
        int points,
        int maxPoints,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        @Nullable OffsetDateTime settledAt,
        @Schema(description = "Set while a postponed match holds the bet") @Nullable OffsetDateTime heldAt
) {
}
