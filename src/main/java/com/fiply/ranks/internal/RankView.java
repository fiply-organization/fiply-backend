package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Schema(description = "The player's standing on the rank ladder in the current act of the rank season (or the one that just "
        + "ended, during the break). The bar is progress inside the division and moves with the player's own "
        + "accuracy over the rank window, the latest windowSize settled match bets: it climbs while their form beats what the division "
        + "expects and falls while it does not. Past 100 the player moves up a division and starts at 0; below 0 "
        + "they move down one and start at 75. Past 100 in Diamond V the player joins the Fiply Elite pool: the bar "
        + "stays at 100 and the same steps go to an uncapped Fiply Elite score that starts at 0. Every day at 10:00 "
        + "Warsaw time the best eliteSize players of the pool (score, then accuracy, then id) are MASTER, the rest of "
        + "the pool is Diamond V; a player who drops out of that top keeps the score. A score below 0 leaves the "
        + "pool at once, back to Diamond V with the bar at 75, unless the promotion shield still holds it at 0. "
        + "The pool and the score start again in every act.")
public record RankView(
        @Schema(description = "Sport the rank belongs to; only football today", example = "football") String sport,
        RankTier tier,
        @Schema(description = "The bar, 0..100, the same number as progress.current once ranked; 0 while unranked")
        int rating,
        @Schema(description = "Ranked: the bar out of 100. Unranked: settled bets towards the first rank, "
                + "out of firstRankThreshold; out of 1 in act 2 for a player who ended act 1 ranked, since their "
                + "first settled bet brings that rank back, two divisions lower") Progress progress,
        @Schema(description = "Settled match bets in the season a player needs for the first rank, from the "
                + "server's configuration; the same for everybody, ranked or not", example = "15")
        int firstRankThreshold,
        @Schema(description = "Settled match bets in this season, void ones excluded. Not the window: see "
                + "windowPredictions") int settledPredictions,
        @Schema(description = "Settled match bets inside the window the rank is counted from, "
                + "min(settledPredictions, windowSize): the \"Ostatnie typy\" figure", example = "50")
        int windowPredictions,
        @Schema(description = "How many of the latest settled match bets the rank counts, from the server's "
                + "configuration", example = "50") int windowSize,
        @Schema(description = "Points earned by the settled match bets inside the rank window: the "
                + "\"Zdobyte punkty\" figure. Not the bar and not the season total; 0 before the first bet",
                example = "37") int windowPoints,
        @Schema(description = "Points divided by the most they could earn over the rank window (the latest "
                + "windowSize settled match bets), 0..1; null before the first one", example = "0.31")
        @Nullable Double accuracy,
        @Schema(description = "Settled match bets of this season that earned something (result WON), a "
                + "winner-only hit on the score included; 0 before the first one", example = "41")
        int wonPredictions,
        @Schema(description = "When the tier last changed in this season, null before the first rank")
        @Nullable OffsetDateTime changedAt,
        @Schema(description = "Highest tier reached this season, null before the first rank") @Nullable RankTier peakTier,
        @Schema(description = "Place within the tier among every player of the sport, the ladder's placeInTier: in "
                + "MASTER the place in Fiply Elite. Null while unranked", example = "5") @Nullable Integer position,
        @Schema(description = "Uncapped Fiply Elite score, rounded down, the key that orders the pool and Fiply "
                + "Elite. Set in MASTER and for a Diamond V player in the pool, null otherwise", example = "312")
        @Nullable Integer eliteScore,
        @Schema(description = "MASTER only: eliteScore of the player one place higher in Fiply Elite. Null in "
                + "1st place and outside MASTER", example = "330") @Nullable Integer aboveScore,
        @Schema(description = "MASTER in 1st place only: eliteScore minus that of the 2nd place. Null otherwise and "
                + "when Fiply Elite has nobody else", example = "12") @Nullable Integer leadOverSecond,
        @Schema(description = "Diamond V in the pool only: eliteScore of the last place in Fiply Elite while it is "
                + "full, the score to pass by the next daily check. Null otherwise and while Fiply Elite has a free "
                + "place", example = "140") @Nullable Integer eliteCutScore,
        @Schema(description = "The longest run of settled matches in a row, by kickoff, among the matches that "
                + "kicked off in this rank season, in which the player's bets on the match earned at least one point "
                + "between them. Counted the same way as the lifetime longestPointsStreak in /api/me/stats; 0 until "
                + "a settled match of the season earned something", example = "4") int longestPointsStreak,
        RankSeasonView season,
        @Schema(description = "The day the next act starts (act 2, or act 1 of the next season), for labels")
        LocalDate nextSeasonStartsOn,
        @Schema(description = "The moment the next act starts, midnight Warsaw time, for counting down",
                example = "2027-07-17T00:00:00+02:00") OffsetDateTime nextSeasonStartsAt
) {

    @Schema(description = "Progress inside the current tier.")
    public record Progress(int current, int target) {
    }
}
