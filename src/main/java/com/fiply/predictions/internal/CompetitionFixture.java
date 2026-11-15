package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "A match card for a competition list, with the user's prediction summary.")
public record CompetitionFixture(
        @Schema(description = "Fixture apiId") long fixtureId,
        @Schema(description = "Competition apiId") long competitionId,
        TeamCard home,
        TeamCard away,
        OffsetDateTime kickoffTime,
        @Schema(description = "Predictions lock at this time (equal to kickoff)") OffsetDateTime lockTime,
        @Schema(description = "scheduled | live | finished | postponed | abandoned | cancelled") String status,
        @Schema(description = "Live minute when in play, otherwise null") @Nullable Integer liveMinute,
        @Schema(description = "Added time on top of liveMinute, so a card prints 45+2'; null when none is being "
                + "played or the match is not live. Read every minute with the rest of the list, so it can lag "
                + "behind the pitch by up to a minute") @Nullable Integer liveExtraMinute,
        @Schema(description = "Part of the match being played, null unless live: FIRST_HALF, HALF_TIME, "
                + "SECOND_HALF, BREAK_BEFORE_EXTRA_TIME, EXTRA_TIME, EXTRA_TIME_BREAK, BREAK_BEFORE_PENALTIES, "
                + "PENALTIES, INTERRUPTED; see LivePeriod for how the three breaks are told apart")
        @Nullable String livePeriod,
        @Schema(description = "Current/final score, null before kickoff") @Nullable Score score,
        @Schema(description = "Round as the provider names it, for example \"Regular Season - 12\", "
                + "\"Semi-finals\" or \"Final\". Null when the provider gives none. The wording is the "
                + "provider's, so match on it loosely rather than parsing it into a fixed ladder")
        @Nullable String round,
        @Schema(description = "The user's prediction summary. Always present, with betsPlaced 0 when nothing is "
                + "placed, so the card can print how many markets the match offers")
        Summary prediction,
        @Schema(description = "The player's bets on this match, one per market, with "
                + "the same per-market outcome as /api/fixtures/{fixtureId}/prediction/result: while a bet is "
                + "PENDING its outcome and points are null. Filled only in a prediction history "
                + "(/api/me/predictions), where it is the history owner's bets, "
                + "and in /api/me/compare/{userId}/fixtures and /api/users/{userId}/fixtures, where it is the "
                + "other player's; empty when that "
                + "player did not bet on the match; null in every other list")
        @Nullable List<PredictionResultView.BetResult> bets,
        @Schema(description = "The caller's own bets on the same match, for comparing "
                + "side by side, shaped like bets; empty when the caller did not bet on it. Filled only in "
                + "/api/me/compare/{userId}/fixtures and /api/users/{userId}/fixtures; null everywhere else, "
                + "my own history included")
        @Nullable List<PredictionResultView.BetResult> viewerBets
) {

    @Schema(description = "Team card: id, name, short code, crest.")
    public record TeamCard(
            long id,
            String name,
            @Schema(description = "Short code shown on match cards", example = "FCB") @Nullable String code,
            @Nullable String crest
    ) {
    }

    @Schema(description = "Score line. Penalties are null unless the tie actually went to a shoot-out, "
            + "and home/away stay the score at the end of play, which is what bets are settled against.")
    public record Score(
            @Nullable Integer home,
            @Nullable Integer away,
            @Schema(description = "Shoot-out score, null when there was none") @Nullable Integer penaltyHome,
            @Schema(description = "Shoot-out score, null when there was none") @Nullable Integer penaltyAway
    ) {
    }

    @Schema(name = "MatchPredictionSummary", description = "Compact prediction summary.")
    public record Summary(
            @Schema(description = "Markets the user has picked on this match, 0 when none") int betsPlaced,
            @Schema(description = "Markets the match offers, the same for every match") int betsTotal,
            @Schema(description = "Predicted score, null when the score bet was not placed", example = "2:1")
            @Nullable String exactScoreLabel,
            @Schema(description = "Whether the user's bets on this match have been settled") boolean resolved,
            @Schema(description = "Points earned, null until settled") @Nullable Integer points,
            @Schema(description = "How many of the user's bets hit, null until settled. A void match settles "
                    + "with 0 hits and 0 points")
            @Nullable Integer hits
    ) {
    }
}
