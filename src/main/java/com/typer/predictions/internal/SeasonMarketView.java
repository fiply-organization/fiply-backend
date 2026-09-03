package com.typer.predictions.internal;

import com.typer.shared.game.PredictionOutcome;
import com.typer.shared.game.SeasonMarketType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "One season-long market of a competition, with the caller's pick and, once the season "
        + "is over, how it turned out. Markets that cannot be settled for a competition are not listed at "
        + "all: a cup is decided in a final and relegates nobody, so it offers the winner and the four "
        + "player markets, but never the bottom side.")
public record SeasonMarketView(
        @Schema(description = "Competition apiId") long leagueApiId,
        @Schema(description = "Season the market belongs to") int seasonYear,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String seasonLabel,
        SeasonMarketType type,
        @Schema(description = "TEAM markets open the team picker, PLAYER markets the player picker")
        SeasonMarketType.Candidate candidate,
        @Schema(description = "Picks close at midnight of the season's start date, taken from the season "
                + "itself rather than from the fixtures we happen to have synced. Null when the season "
                + "carries no start date yet, in which case the market counts as open")
        OffsetDateTime deadline,
        @Schema(description = "OPEN while picks are accepted, CLOSED after the deadline, RESOLVED once settled")
        Status status,
        @Schema(description = "What the caller picked, null when nothing is picked") Pick myPick,
        @Schema(description = "The actual winner, null until the market is resolved") Pick result,
        @Schema(description = "Granular outcome of the caller's pick, null until resolved") PredictionOutcome outcome,
        @Schema(description = "Points the caller's pick earned, null until resolved") Integer points,
        @Schema(description = "How everyone picked this market, null while it is still OPEN: before the "
                + "deadline a popularity bar would just be a copying aid, the same rule that hides other "
                + "people's match bets until kickoff. Null as well once picks close on a market nobody bet on")
        Distribution distribution
) {

    @Schema(description = "A picked or winning candidate: a team for TEAM markets, a player for PLAYER ones.")
    public record Pick(
            @Schema(description = "Team or player apiId, depending on the market") long id,
            @Schema(description = "Name resolved at read time, null when the candidate is no longer known")
            String name,
            @Schema(description = "Team logo or player photo, so a saved pick renders without asking the "
                    + "picker again. Null when the candidate is no longer known or carries no image")
            String imageUrl
    ) {
    }

    @Schema(description = "Popularity of a market. Only the three most picked candidates are listed, "
            + "while totalCount covers every pick placed on the market.")
    public record Distribution(
            @Schema(description = "All picks placed on this market, not just the listed candidates")
            long totalCount,
            List<Option> options
    ) {
    }

    @Schema(description = "One candidate of a market and how many people picked it.")
    public record Option(
            Pick candidate,
            @Schema(description = "Picks on this candidate") long count,
            @Schema(description = "Share of totalCount, rounded to a whole percent") int percent
    ) {
    }

    @Schema(description = "Lifecycle of a market.")
    public enum Status {
        OPEN, CLOSED, RESOLVED
    }

    @Schema(description = "All markets of a competition plus how many the caller has picked.")
    public record Summary(
            @Schema(description = "Competition apiId") long leagueApiId,
            int seasonYear,
            String seasonLabel,
            @Schema(description = "Markets the caller has picked") int betsPlaced,
            @Schema(description = "Markets offered for this competition") int betsTotal,
            @Schema(description = "When picks close: midnight of the season's start date, null when the "
                    + "season carries no start date yet")
            OffsetDateTime deadline,
            List<SeasonMarketView> markets
    ) {
    }
}
