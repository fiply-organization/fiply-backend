package com.typer.predictions.internal;

import com.typer.shared.game.BetType;
import com.typer.shared.game.CardsBucket;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "How everyone bet on a match, revealed once predictions lock at kickoff. "
        + "Before the lock this comes back with locked=false and no markets, never 403.")
public record PredictionDistribution(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "True from kickoff onwards; the markets below are empty until then") boolean locked,
        @Schema(description = "One entry per bet type, each with its three most popular options")
        List<MarketDistribution> markets
) {

    @Schema(description = "Popularity of one bet type. Only the top three options are listed, "
            + "while totalCount covers every prediction placed on this market.")
    public record MarketDistribution(
            @Schema(description = "EXACT_SCORE/SCORER/ASSIST/CARDS") BetType betType,
            @Schema(description = "All predictions placed on this market, not just the listed options")
            long totalCount,
            List<MarketOption> options
    ) {
    }

    @Schema(description = "One option of a market. Exactly one of the value groups is filled, "
            + "depending on betType: homeGoals+awayGoals for EXACT_SCORE, player for SCORER and "
            + "ASSIST, cardsBucket for CARDS. Display text is the client's job, so no labels here.")
    public record MarketOption(
            @Schema(description = "EXACT_SCORE only") Integer homeGoals,
            @Schema(description = "EXACT_SCORE only") Integer awayGoals,
            @Schema(description = "SCORER and ASSIST only") PlayerRef player,
            @Schema(description = "CARDS only") CardsBucket cardsBucket,
            @Schema(description = "Predictions on this option") long count,
            @Schema(description = "Share of totalCount, rounded to a whole percent") int percent,
            @Schema(description = "True when this option is what the match currently says: the score "
                    + "right now, a player who has already scored or assisted, the bucket the cards "
                    + "are in. Only ever set on options that are listed, so an actual scorer outside "
                    + "the top three stays unmarked")
            boolean live
    ) {
    }

    @Schema(description = "A picked player, name resolved at read time.")
    public record PlayerRef(long id, String name) {
    }
}
