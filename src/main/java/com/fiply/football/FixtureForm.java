package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Form tab of a match: recent results of both teams, their head to head, "
        + "and the provider's pre-match comparison. Everything is as it stood before this match's kickoff, "
        + "also for a match long finished: only matches played before it count, and the match itself never "
        + "counts towards its own form. Recent results are the five latest matches in any competition, "
        + "friendlies left out: those we have synced, plus, for a team playing within a week whose own "
        + "matches we lack (a competition we do not follow, or the start of a season), its latest matches "
        + "from the provider. A match further back in time may list only the matches we have synced.")
public record FixtureForm(
        @Schema(description = "Fixture apiId") long fixtureApiId,
        TeamForm home,
        TeamForm away,
        HeadToHead headToHead,
        @Schema(description = "Provider comparison, null when it has not published one for this match")
        @Nullable MatchPotential potential,
        @Schema(description = "Competitions the two teams have recent matches in, for the filter chips. "
                + "Always the unfiltered set, so narrowing by competition does not shrink the chips")
        List<CompetitionRef> availableCompetitions
) {

    @Schema(description = "A competition offered as a form filter chip.")
    public record CompetitionRef(
            @Schema(description = "Competition apiId, pass it back as the competition parameter") long apiId,
            String name
    ) {
    }

    @Schema(description = "One team's recent form.")
    public record TeamForm(
            TeamInfo team,
            @Schema(description = "Recent results, newest last, one character per match in recentMatches. "
                    + "A match played without a known result, an awarded win or a walkover, is a dash "
                    + "rather than a guess, so the string always has as many characters as there are "
                    + "matches and never disagrees with the streaks below",
                    example = "WWD-L") String form,
            @Schema(description = "Goals scored across the listed matches") int goalsFor,
            @Schema(description = "Goals conceded across the listed matches") int goalsAgainst,
            @Schema(description = "Wins in a row, counting back from the latest match. A match without a "
                    + "known result breaks the run, the same way the dash breaks the form string")
            int winStreak,
            @Schema(description = "Matches without conceding, counting back from the latest match. Broken "
                    + "by a match without a known result, the same way winStreak is")
            int cleanSheetStreak,
            List<RecentMatch> recentMatches
    ) {
    }

    @Schema(description = "A finished match as shown in the form list.")
    public record RecentMatch(
            @Schema(description = "Fixture apiId") long fixtureApiId,
            OffsetDateTime kickoffAt,
            @Schema(description = "Competition apiId") long competitionApiId,
            String competitionName,
            @Schema(description = "Competition logo URL, null when the provider has none")
            @Nullable String competitionLogo,
            TeamInfo opponent,
            @Schema(description = "True when the team of this list played at home") boolean playedAtHome,
            @Nullable Integer goalsFor,
            @Nullable Integer goalsAgainst,
            @Schema(description = "W, D or L from the point of view of the team of this list", example = "W")
            @Nullable String outcome
    ) {
    }

    @Schema(description = "Head to head record, from the home team's point of view: the five latest "
            + "meetings before this match, newest first, in any competition and any season the provider "
            + "knows, friendlies left out. Earlier seasons are fetched for matches due within a week, "
            + "so a match further ahead may list only the meetings we have synced ourselves.")
    public record HeadToHead(int homeWins, int draws, int awayWins, List<RecentMatch> matches) {
    }

    @Schema(description = "Pre-match comparison from the provider. Values are percentages that "
            + "add up to 100 across the pair.")
    public record MatchPotential(
            @Nullable Integer percentHome,
            @Nullable Integer percentDraw,
            @Nullable Integer percentAway,
            @Schema(description = "apiId of the team the provider favours, null when it expects a draw")
            @Nullable Long favouriteTeamApiId,
            @Nullable String advice,
            @Schema(description = "The seven comparison rows, in display order") List<Comparison> comparisons
    ) {
    }

    @Schema(description = "One comparison row.")
    public record Comparison(
            @Schema(description = "FORM/ATTACK/DEFENCE/RESULT_FORECAST/HEAD_TO_HEAD/GOALS/FAVOURITE")
            String metric,
            @Nullable Integer home,
            @Nullable Integer away
    ) {
    }
}
