package com.fiply.predictions.internal;

import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "How everyone bet on a match, revealed once predictions lock at kickoff. "
        + "Before the lock this comes back with locked=false and no markets, never 403.")
public record PredictionDistribution(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "True from kickoff onwards; the markets below are empty until then") boolean locked,
        @Schema(description = "One entry per bet type, each with its three most popular options")
        List<MarketDistribution> markets
) {

    @Schema(description = "Popularity of one bet type. The three most popular options are listed, and on "
            + "top of them whatever the match currently says and the caller's own bet whenever those fall "
            + "outside the three, so a card never has to leave either of them out. totalCount covers every "
            + "prediction placed on this market, so \"other\" is totalCount minus the listed counts.")
    public record MarketDistribution(
            @Schema(description = "EXACT_SCORE/SCORER/ASSIST/CARDS") BetType betType,
            @Schema(description = "All predictions placed on this market, not just the listed options")
            long totalCount,
            @Schema(description = "Most popular first. A scorer nobody backed still shows up once he "
                    + "scores, with a count of zero")
            List<MarketOption> options
    ) {
    }

    @Schema(description = "One option of a market. Exactly one of the value groups is filled, "
            + "depending on betType: homeGoals+awayGoals for EXACT_SCORE, player for SCORER and "
            + "ASSIST, cardsBucket for CARDS. Display text is the client's job, so no labels here.")
    public record MarketOption(
            @Schema(description = "EXACT_SCORE only") @Nullable Integer homeGoals,
            @Schema(description = "EXACT_SCORE only") @Nullable Integer awayGoals,
            @Schema(description = "SCORER and ASSIST only") @Nullable PlayerRef player,
            @Schema(description = "CARDS only") @Nullable CardsBucket cardsBucket,
            @Schema(description = "Predictions on this option") long count,
            @Schema(description = "Share of totalCount, rounded to a whole percent") int percent,
            @Schema(description = "True when this option is what the match currently says: the score "
                    + "right now, a player who has already scored or assisted, the bucket the cards "
                    + "are in. Every such option is listed, popular or not, so the card can always "
                    + "show what actually happened")
            boolean live,
            @Schema(description = "True on the option the caller bet on, which is listed even when nobody "
                    + "else picked it, so this bar and the card's footer can never disagree")
            boolean me
    ) {
    }

    @Schema(name = "DistributionPlayerRef", description = "A picked player, name resolved at read time.")
    public record PlayerRef(long id, @Nullable String name) {
    }
}
