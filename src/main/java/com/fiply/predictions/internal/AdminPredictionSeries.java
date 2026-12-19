package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fiply.shared.StatsGrain;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "Predictions over a chosen range of days, counted in the site's display zone. Bets count on "
        + "the day they were first placed, settlements on the day they were settled.")
public record AdminPredictionSeries(
        @Schema(description = "First day of the range") LocalDate from,
        @Schema(description = "Last day of the range, today at the latest") LocalDate to,
        @Schema(description = "How days are split; HOUR falls back to DAY past seven days") StatsGrain grain,
        @Schema(description = "Players who placed at least one new prediction in the range, each counted once")
        long players,
        @Schema(description = "One entry per day or per hour of the range, oldest first, quiet ones included; "
                + "with HOUR it stops at the current hour") List<Day> days,
        @Schema(description = "Bets placed in the range per bet type; SEASON stands for every season-long pick")
        List<BetTypeRow> betTypes,
        @Schema(description = "Bets settled in the range per outcome") List<OutcomeRow> outcomes,
        @Schema(description = "Competitions with the most bets placed in the range, at most twenty")
        List<CompetitionRow> competitions,
        @Schema(description = "Players with the most points from bets settled in the range, at most twenty")
        List<PlayerRow> topPlayers,
        @Schema(description = "Matches kicking off in the range with the most bets, at most fifteen")
        List<FixtureRow> topFixtures,
        @Schema(description = "Bets placed in the range per hour of the day, 24 entries from midnight")
        List<Long> hours,
        @Schema(description = "Bets placed in the range per weekday, 7 entries from Monday") List<Long> weekdays,
        @Schema(description = "Match bets placed in the range by how long before kickoff they were first placed")
        List<LeadTimeRow> leadTimes
) {

    @Schema(name = "AdminPredictionSeriesDay")
    public record Day(
            LocalDate day,
            @Schema(description = "Start of the day or hour in the display zone") LocalDateTime start,
            @Schema(description = "Match bets first placed that day or hour") long matchBets,
            @Schema(description = "Season-long picks first placed that day") long seasonPicks,
            @Schema(description = "Players who placed at least one new prediction that day") long players,
            @Schema(description = "Players whose very first prediction fell on that day") long newPlayers,
            @Schema(description = "Bets settled WON or LOST that day") long settled,
            @Schema(description = "Of those, the ones WON") long won,
            @Schema(description = "Points awarded by the bets settled that day") long points
    ) {
    }

    @Schema(name = "AdminPredictionBetType")
    public record BetTypeRow(
            @Schema(description = "EXACT_SCORE, SCORER, ASSIST, CARDS or SEASON", example = "EXACT_SCORE") String betType,
            long bets,
            @Schema(description = "Of those, settled WON or LOST") long settled,
            long won,
            long points
    ) {
    }

    @Schema(name = "AdminPredictionOutcome")
    public record OutcomeRow(
            @Schema(description = "EXACT_HIT, WINNER_HIT, HIT, MISS or VOID", example = "EXACT_HIT") String outcome,
            long bets
    ) {
    }

    @Schema(name = "AdminPredictionCompetition")
    public record CompetitionRow(long leagueApiId, long bets, long players, long points) {
    }

    @Schema(name = "AdminPredictionTopPlayer")
    public record PlayerRow(
            UUID userId,
            @Schema(description = "Null when the account is gone") @Nullable String login,
            @Schema(description = "Bets settled WON or LOST in the range") long settled,
            long won,
            long points
    ) {
    }

    @Schema(name = "AdminPredictionTopFixture")
    public record FixtureRow(
            long fixtureApiId,
            long leagueApiId,
            @Schema(description = "Null when the match is missing from the catalogue") @Nullable String home,
            @Nullable String away,
            @Nullable OffsetDateTime kickoffAt,
            long bets,
            long players
    ) {
    }

    @Schema(name = "AdminPredictionLeadTime")
    public record LeadTimeRow(
            @Schema(description = "UNDER_1H, UNDER_6H, UNDER_24H, UNDER_3D or LONGER", example = "UNDER_6H")
            String bucket,
            long bets
    ) {
    }
}
