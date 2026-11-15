package com.fiply.football.internal;

import com.fiply.football.KnockoutRound;
import com.fiply.football.SeasonProgress;
import com.fiply.football.internal.domain.RoundTally;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class SeasonProgressCalculatorTest {

    private static final LocalDate START = LocalDate.parse("2026-08-15");
    private static final LocalDate END = LocalDate.parse("2027-05-30");
    private static final OffsetDateTime AUGUST = OffsetDateTime.parse("2026-08-20T19:00:00Z");

    private static RoundTally played(String round, long fixtures, OffsetDateTime kickoff) {
        return new RoundTally(1L, round, fixtures, fixtures, null, kickoff);
    }

    private static RoundTally ahead(String round, long fixtures, OffsetDateTime kickoff) {
        return new RoundTally(1L, round, fixtures, 0L, kickoff, kickoff);
    }

    @Test
    void aLeagueCountsItsMatchdays() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(
                played("Regular Season - 1", 10, AUGUST),
                played("Regular Season - 2", 10, AUGUST.plusWeeks(1)),
                ahead("Regular Season - 3", 10, AUGUST.plusWeeks(2)),
                ahead("Regular Season - 38", 10, AUGUST.plusWeeks(40))), START, END);

        assertThat(progress.roundsPlayed()).isEqualTo(2);
        assertThat(progress.roundsTotal())
                .as("the total comes from the highest matchday number, not from how many we happen to have")
                .isEqualTo(38);
        assertThat(progress.played()).isEqualTo(0.5, within(1e-9));
        assertThat(progress.stage()).isNull();
        assertThat(progress.startsOn()).isEqualTo(START);
        assertThat(progress.endsOn()).isEqualTo(END);
    }

    @Test
    void parallelDivisionsShareTheirMatchdays() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(
                played("League A - 1", 8, AUGUST),
                played("League B - 1", 8, AUGUST),
                played("League C - 1", 8, AUGUST),
                played("League A - 2", 8, AUGUST.plusDays(3)),
                ahead("League B - 2", 8, AUGUST.plusDays(3)),
                ahead("League A - 6", 8, AUGUST.plusMonths(2)),
                ahead("League B - 6", 8, AUGUST.plusMonths(2))), START, END);

        assertThat(progress.roundsPlayed())
                .as("a matchday is played once every division has played it")
                .isEqualTo(1);
        assertThat(progress.roundsTotal()).isEqualTo(6);
    }

    @Test
    void aCupNamesTheRoundUnderWay() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(
                played("1st Round", 32, AUGUST),
                played("Round of 16", 8, AUGUST.plusMonths(2)),
                ahead("Quarter-finals", 4, AUGUST.plusMonths(4)),
                ahead("Final", 1, AUGUST.plusMonths(8))), START, END);

        assertThat(progress.stage()).isEqualTo(KnockoutRound.QUARTER_FINALS);
        assertThat(progress.stageLabel()).isEqualTo("Quarter-finals");
        assertThat(progress.roundsTotal()).as("a cup has no numbered rounds").isNull();
    }

    @Test
    void aRoundOf32AfterTheLeaguePhaseIsThePlayOff() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(
                played("League Stage - 8", 18, AUGUST.plusMonths(5)),
                ahead("Round of 32", 16, AUGUST.plusMonths(6))), START, END);

        assertThat(progress.stage()).isEqualTo(KnockoutRound.PLAY_OFF);
        assertThat(progress.stageLabel()).isEqualTo("Round of 32");
    }

    @Test
    void anEarlyCupRoundKeepsTheProvidersName() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(ahead("2nd Round", 32, AUGUST)), START, END);

        assertThat(progress.stage()).isEqualTo(KnockoutRound.OTHER);
        assertThat(progress.stageLabel()).isEqualTo("2nd Round");
    }

    @Test
    void aLeaguePhaseWithTheBracketAlreadyScheduledIsStillInItsRounds() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(
                played("Play-offs", 20, AUGUST),
                played("League Stage - 1", 18, AUGUST.plusWeeks(4)),
                ahead("League Stage - 2", 18, AUGUST.plusWeeks(6)),
                ahead("Knockout Round Play-offs", 16, AUGUST.plusMonths(6))), START, END);

        assertThat(progress.stage())
                .as("the qualifiers are over and the bracket comes after the league phase, which is under way")
                .isNull();
        assertThat(progress.roundsPlayed()).isEqualTo(1);
        assertThat(progress.roundsTotal()).isEqualTo(2);
    }

    @Test
    void aFinishedCupShowsItsLastRound() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(
                played("Semi-finals", 2, AUGUST),
                played("Final", 1, AUGUST.plusMonths(1))), START, END);

        assertThat(progress.stage()).isEqualTo(KnockoutRound.FINAL);
        assertThat(progress.played()).isEqualTo(1.0);
    }

    @Test
    void aSeasonWithoutFixturesIsAtZero() {
        SeasonProgress progress = SeasonProgressCalculator.of(List.of(), START, END);

        assertThat(progress.played()).isZero();
        assertThat(progress.roundsPlayed()).isNull();
        assertThat(progress.stage()).isNull();
    }
}
