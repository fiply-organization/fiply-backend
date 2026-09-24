package com.typer.groups.internal.web;

import com.typer.groups.RulesetPoints;
import com.typer.groups.SeasonMarketScoring;
import com.typer.shared.game.BetType;
import com.typer.shared.game.SeasonMarketType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Arrays;
import java.util.List;

@Schema(description = "What each kind of hit pays. A miss is always zero and points are never negative.")
record ScoringRulesView(
        @Schema(description = "Both goals right") int exactScore,
        @Schema(description = "Only the winner or the draw right, not the goals") int winner,
        @Schema(description = "Scorer bet hit. A penalty counts; an own goal and a missed penalty do not")
        int scorer,
        @Schema(description = "Assist bet hit") int assist,
        @Schema(description = "Cards bucket right: NONE for no cards, UNDER_3 for one or two, "
                + "OVER_3 for three or more")
        int cards,
        @Schema(description = "Bets on one match that are scored independently of each other") int matchBets,
        @Schema(description = "What a hit on each season-long market pays. The same everywhere, whatever the "
                + "group; the competition's own market list says which of them it offers")
        List<SeasonMarketPoints> seasonMarkets
) {

    @Schema(name = "SeasonMarketPoints", description = "What a hit on one season-long market pays.")
    record SeasonMarketPoints(
            SeasonMarketType type,
            @Schema(description = "In a competition settled by its table, such as La Liga") int league,
            @Schema(description = "In a competition a final decides: a domestic cup or the Champions League, "
                    + "Europa League and Conference League") int decidedByFinal
    ) {
    }

    static ScoringRulesView from(RulesetPoints ruleset) {
        return new ScoringRulesView(
                ruleset.exactScore(),
                ruleset.winner(),
                ruleset.scorer(),
                ruleset.assist(),
                ruleset.cards(),
                BetType.values().length,
                Arrays.stream(SeasonMarketType.values())
                        .map(type -> new SeasonMarketPoints(type, SeasonMarketScoring.pointsFor(type, false),
                                SeasonMarketScoring.pointsFor(type, true)))
                        .toList());
    }
}
