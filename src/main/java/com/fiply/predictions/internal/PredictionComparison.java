package com.fiply.predictions.internal;

import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import com.fiply.shared.game.PredictionOutcome;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "Two players' bets on one match, side by side. Left is the player who was tapped, "
        + "right is the player asking. Only ever available after predictions lock, and only between "
        + "players who share a group.")
public record PredictionComparison(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "Always true: this never returns anything before the lock") boolean locked,
        @Schema(description = "The player who was tapped in the ranking") Side left,
        @Schema(description = "The player asking") Side right,
        @Schema(description = "One entry per bet type either side placed, in bet type order")
        List<Row> rows
) {

    @Schema(name = "ComparisonSide", description = "Header of one column: this player's numbers on this "
            + "match, not their lifetime ones.")
    public record Side(
            UUID userId,
            String login,
            @Schema(description = "Avatar URL, null when the player has none") String avatar,
            @Schema(description = "Bets this player placed on the match") int betsPlaced,
            @Schema(description = "Bets that could be placed") int betsTotal,
            @Schema(description = "Points from this match, null while it is still being played")
            Integer points
    ) {
    }

    @Schema(name = "ComparisonRow", description = "One market, with both players' picks. A side is null "
            + "when that player did not bet on this market.")
    public record Row(
            @Schema(description = "EXACT_SCORE/SCORER/ASSIST/CARDS") BetType betType,
            Pick left,
            Pick right
    ) {
    }

    @Schema(name = "ComparisonPick", description = "One player's pick on one market. Exactly one of the "
            + "value groups is filled, matching betType, the same way the popularity endpoint reports options.")
    public record Pick(
            @Schema(description = "EXACT_SCORE only") Integer homeGoals,
            @Schema(description = "EXACT_SCORE only") Integer awayGoals,
            @Schema(description = "SCORER and ASSIST only") PlayerRef player,
            @Schema(description = "CARDS only") CardsBucket cardsBucket,
            @Schema(description = "Granular outcome, null while the match is still being played")
            PredictionOutcome outcome,
            @Schema(description = "Points this pick earned, null while the match is still being played")
            Integer points
    ) {
    }

    @Schema(name = "ComparisonPlayerRef", description = "A picked player, name resolved at read time.")
    public record PlayerRef(long id, String name) {
    }
}
