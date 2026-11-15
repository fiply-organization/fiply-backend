package com.fiply.predictions.internal;

import com.fiply.football.FixtureLineups;
import com.fiply.shared.game.PredictionOutcome;
import com.fiply.shared.game.SeasonMarketType;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "One season-long market of a competition, with the caller's pick and, once the season "
        + "is over, how it turned out. Markets that cannot be settled for a competition are not listed at "
        + "all, so this list is the only source of truth about what is on offer: a domestic league offers "
        + "six and drops RUNNER_UP because it plays no final, a cup drops WORST_RELEGATED because it "
        + "relegates nobody, a competition of groups alone with no knockout drops all three team markets "
        + "because rank restarts in every group (a World Cup is a cup: its groups lead to a final, so it "
        + "offers six), and a European competition adds LEAGUE_PHASE_WINNER and LEAGUE_PHASE_LAST on top, "
        + "because it plays a table first and a bracket afterwards.")
public record SeasonMarketView(
        @Schema(description = "Competition apiId") long leagueApiId,
        @Schema(description = "Season the market belongs to") int seasonYear,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") String seasonLabel,
        SeasonMarketType type,
        @Schema(description = "TEAM markets open the team picker, PLAYER markets the player picker")
        SeasonMarketType.Candidate candidate,
        @Schema(description = "When picks on this market close, which is per market and not per competition. "
                + "Almost everything closes at the season's first whistle: the earliest kickoff we have, "
                + "provided it falls on the season's start date, and midnight of that date while it does not "
                + "(a fixture on another day is not the first one). The two "
                + "markets a final settles are the exception in a competition that plays a league phase "
                + "first: they close at the first knockout kickoff, so the bracket can be picked once its "
                + "participants are known. Null when the date is not known yet, in which case the market "
                + "counts as open")
        @Nullable OffsetDateTime deadline,
        @Schema(description = "UPCOMING before the market opens (only the two final markets of a competition "
                + "with a league phase), OPEN while picks are accepted, CLOSED after the deadline, RESOLVED "
                + "once settled. A market the data never decided is voided a month after the last match and "
                + "is RESOLVED too, with results empty and a pick's outcome VOID")
        Status status,
        @Schema(description = "What the caller picked, null when nothing is picked") @Nullable Pick myPick,
        @Schema(description = "Every candidate a pick hits with, empty until the market is resolved and "
                + "empty for good when it was voided. Usually "
                + "one, but WORST_RELEGATED lists every side relegated directly (a relegation play-off spot "
                + "is not one of them), and a player board lists everyone level at the top rather than "
                + "picking one by a tie-break")
        List<Pick> results,
        @Schema(description = "Granular outcome of the caller's pick, null until resolved") @Nullable PredictionOutcome outcome,
        @Schema(description = "What a hit on this market pays in this competition, the same for everyone")
        int pointsForHit,
        @Schema(description = "Points the caller's pick earned, null until resolved") @Nullable Integer points,
        @Schema(description = "How everyone picked this market, null while it is still OPEN: before the "
                + "deadline a popularity bar would just be a copying aid, the same rule that hides other "
                + "people's match bets until kickoff. Null as well once picks close on a market nobody bet on")
        @Nullable Distribution distribution
) {

    @Schema(name = "SeasonMarketPick",
            description = "A picked or winning candidate: a team for TEAM markets, a player for PLAYER ones.")
    public record Pick(
            @Schema(description = "Team or player apiId, depending on the market") long id,
            @Schema(description = "Name resolved at read time, null when the candidate is no longer known")
            @Nullable String name,
            @Schema(description = "Team logo, so a saved pick renders without asking the picker again. Null "
                    + "when the candidate is no longer known or carries no image, and always null for a player: "
                    + "Fiply shows no photos of real people, for licensing reasons")
            @Nullable String imageUrl,
            @Schema(description = "Only on myPick of a PLAYER market, null everywhere else: the previous "
                    + "season or edition of this competition, as PlayerCandidate.previousSeasonLabel. Null "
                    + "when we hold no previous season", example = "25/26")
            @Nullable String previousSeasonLabel,
            @Schema(description = "Only on myPick of a PLAYER market: the picked player's numbers in that "
                    + "season, the same line the picker prints, so a player from outside the picker's list "
                    + "still has it. Null while previousSeasonLabel is set means the player did not play in it")
            @Nullable PastFigures previousSeason,
            @Schema(description = "A player's shirt number at his club, as PlayerCandidate.shirtNumber; null when "
                    + "unknown and always null for a team") @Nullable Integer shirtNumber,
            @Schema(description = "Default home kit of a player's club, as PlayerLeader.kit; null when we know no "
                    + "colours for it and always null for a team") FixtureLineups.@Nullable Kit kit
    ) {
    }

    @Schema(name = "SeasonMarketPickPastFigures",
            description = "A picked player's numbers in the previous season or edition, read the same way as "
                    + "PlayerPastFigures: null is unknown, 0 is zero.")
    public record PastFigures(
            @Schema(description = "Goals, null when the provider reported none") @Nullable Integer goals,
            @Schema(description = "Assists, null when the provider reported none") @Nullable Integer assists,
            @Schema(description = "Clean sheets, null when we did not collect that season's line-ups")
            @Nullable Integer cleanSheets
    ) {
    }

    @Schema(name = "SeasonMarketDistribution",
            description = "Popularity of a market. The three most picked candidates are listed, and on top "
                    + "of them the caller's own pick and every winning candidate that falls outside the "
                    + "three, so a card never has to leave any of them out. totalCount covers every "
                    + "pick placed on the market, so \"other\" is totalCount minus the listed counts.")
    public record Distribution(
            @Schema(description = "All picks placed on this market, not just the listed candidates")
            long totalCount,
            @Schema(description = "Most picked first, then the caller's pick and the winners the three left "
                    + "out. Every entry carries a real count, so a winner nobody picked shows up with zero")
            List<Option> options
    ) {
    }

    @Schema(name = "SeasonMarketOption", description = "One candidate of a market and how many people picked it.")
    public record Option(
            Pick candidate,
            @Schema(description = "Picks on this candidate") long count,
            @Schema(description = "Share of totalCount, rounded to a whole percent") int percent,
            @Schema(description = "True on every candidate in results, so the client can pin them to the "
                    + "top of the list. Always false while the market is unresolved")
            boolean winner,
            @Schema(description = "True on the candidate the caller picked") boolean me
    ) {
    }

    @Schema(name = "SeasonMarketStatus", description = "Lifecycle of a market. UPCOMING comes before OPEN "
            + "only where a competition plays a league phase and then a bracket: the two markets a final "
            + "settles open once the knockout play-offs are over, when it is known who is still in, and "
            + "until then take no picks and count in no total.")
    public enum Status {
        UPCOMING, OPEN, CLOSED, RESOLVED
    }

    @Schema(name = "SeasonMarketSummary",
            description = "All markets of a competition plus how many the caller has picked.")
    public record Summary(
            @Schema(description = "Competition apiId") long leagueApiId,
            int seasonYear,
            String seasonLabel,
            @Schema(description = "Markets the caller has picked, counted out of betsTotal") int betsPlaced,
            @Schema(description = "Every market offered here that has opened: open, closed and resolved alike, "
                    + "picked or not. An UPCOMING market is not counted until it opens, so a European "
                    + "competition reads x of 6 until the knockout play-offs end and x of 8 after. The markets "
                    + "list itself is unfiltered")
            int betsTotal,
            @Schema(description = "The soonest deadline still ahead across the open markets, so a card can "
                    + "count down without reading every market. Null once nothing is open")
            @Nullable OffsetDateTime deadline,
            @Schema(description = "Always in the same order, with the markets not offered here left out: "
                    + "COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED, LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST, "
                    + "TOP_SCORER, TOP_ASSISTS, MOST_CLEAN_SHEETS_GK, MOST_CLEAN_SHEETS_DEF")
            List<SeasonMarketView> markets
    ) {
    }
}
