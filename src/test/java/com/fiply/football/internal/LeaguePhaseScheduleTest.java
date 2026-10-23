package com.fiply.football.internal;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.SeasonRoundKickoff;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LeaguePhaseScheduleTest {

    private static final OffsetDateTime QUALIFIER = OffsetDateTime.parse("2026-07-08T18:00:00Z");
    private static final OffsetDateTime QUALIFYING_PLAY_OFF = OffsetDateTime.parse("2026-08-19T19:00:00Z");
    private static final OffsetDateTime LEAGUE_PHASE_OPENER = OffsetDateTime.parse("2026-09-15T16:45:00Z");
    private static final OffsetDateTime LAST_MATCHDAY = OffsetDateTime.parse("2027-01-27T20:00:00Z");
    private static final OffsetDateTime KNOCKOUT_PLAY_OFF = OffsetDateTime.parse("2027-02-16T20:00:00Z");
    private static final OffsetDateTime LAST_SIXTEEN = OffsetDateTime.parse("2027-03-09T20:00:00Z");

    private static SeasonRoundKickoff fixture(String round, OffsetDateTime kickoff, FixtureStatus status) {
        return new SeasonRoundKickoff(1L, round, kickoff, status);
    }

    private static List<SeasonRoundKickoff> throughTheLeaguePhase() {
        return new ArrayList<>(List.of(
                fixture("1st Qualifying Round", QUALIFIER, FixtureStatus.FINISHED),
                fixture("Play-offs", QUALIFYING_PLAY_OFF, FixtureStatus.FINISHED),
                fixture("League Stage - 1", LEAGUE_PHASE_OPENER, FixtureStatus.FINISHED),
                fixture("League Stage - 8", LAST_MATCHDAY, FixtureStatus.FINISHED)));
    }

    @Test
    void theLeaguePhaseStartsAtItsOwnFirstWhistleNotAtTheQualifiers() {
        assertThat(LeaguePhaseSchedule.of(throughTheLeaguePhase()).leaguePhaseStartsAt())
                .isEqualTo(LEAGUE_PHASE_OPENER);
    }

    @Test
    void theQualifyingPlayOffsDoNotCountAsTheKnockoutPlayOffs() {
        LeaguePhaseSchedule schedule = LeaguePhaseSchedule.of(throughTheLeaguePhase());

        assertThat(schedule.playOffsOver())
                .as("August's qualifying play-offs are finished, but they come before the league phase")
                .isFalse();
        assertThat(schedule.bracketStartsAt()).isNull();
    }

    @Test
    void thePlayOffsAreOverOnlyWhenEveryTieHasBeenPlayed() {
        List<SeasonRoundKickoff> fixtures = throughTheLeaguePhase();
        fixtures.add(fixture("Knockout Round Play-offs", KNOCKOUT_PLAY_OFF, FixtureStatus.FINISHED));
        fixtures.add(fixture("Knockout Round Play-offs", KNOCKOUT_PLAY_OFF.plusDays(7), FixtureStatus.UPCOMING));

        assertThat(LeaguePhaseSchedule.of(fixtures).playOffsOver()).isFalse();

        fixtures.removeLast();
        fixtures.add(fixture("Knockout Round Play-offs", KNOCKOUT_PLAY_OFF.plusDays(7), FixtureStatus.FINISHED));
        assertThat(LeaguePhaseSchedule.of(fixtures).playOffsOver()).isTrue();
    }

    @Test
    void theProvidersRoundOf32AfterTheLeaguePhaseIsTheKnockoutPlayOff() {
        List<SeasonRoundKickoff> fixtures = throughTheLeaguePhase();
        fixtures.add(fixture("Round of 32", KNOCKOUT_PLAY_OFF, FixtureStatus.FINISHED));
        fixtures.add(fixture("Round of 32", KNOCKOUT_PLAY_OFF.plusDays(7), FixtureStatus.FINISHED));

        LeaguePhaseSchedule schedule = LeaguePhaseSchedule.of(fixtures);

        assertThat(schedule.playOffsOver()).isTrue();
        assertThat(schedule.bracketStartsAt()).as("the play-off is not the bracket yet").isNull();
    }

    @Test
    void aDrawnLastSixteenOpensTheFinalMarketsAndSetsTheirDeadline() {
        List<SeasonRoundKickoff> fixtures = throughTheLeaguePhase();
        fixtures.add(fixture("Knockout Round Play-offs", KNOCKOUT_PLAY_OFF, FixtureStatus.FINISHED));
        fixtures.add(fixture("Round of 16", LAST_SIXTEEN.plusDays(1), FixtureStatus.UPCOMING));
        fixtures.add(fixture("Round of 16", LAST_SIXTEEN, FixtureStatus.UPCOMING));

        LeaguePhaseSchedule schedule = LeaguePhaseSchedule.of(fixtures);

        assertThat(schedule.playOffsOver()).isTrue();
        assertThat(schedule.bracketStartsAt()).isEqualTo(LAST_SIXTEEN);
    }

    @Test
    void beforeTheDrawNothingIsKnownAndNothingOpensEarly() {
        LeaguePhaseSchedule schedule = LeaguePhaseSchedule.of(List.of(
                fixture("1st Qualifying Round", QUALIFIER, FixtureStatus.FINISHED),
                fixture("Play-offs", QUALIFYING_PLAY_OFF, FixtureStatus.FINISHED)));

        assertThat(schedule.leaguePhaseStartsAt()).isNull();
        assertThat(schedule.playOffsOver()).isFalse();
    }
}
