package com.typer.groups.internal.web;

import com.typer.groups.RulesetPoints;
import com.typer.shared.game.BetType;
import io.swagger.v3.oas.annotations.media.Schema;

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
        @Schema(description = "Season-long market hit") int seasonMarket,
        @Schema(description = "Bets on one match that are scored independently of each other") int matchBets
) {

    static ScoringRulesView from(RulesetPoints ruleset) {
        return new ScoringRulesView(
                ruleset.exactScore(),
                ruleset.winner(),
                ruleset.scorer(),
                ruleset.assist(),
                ruleset.cards(),
                ruleset.seasonMarket(),
                BetType.values().length);
    }
}
