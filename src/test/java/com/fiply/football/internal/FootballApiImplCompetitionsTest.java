package com.fiply.football.internal;

import com.fiply.football.CompetitionInfo;
import com.fiply.football.FixtureEventInfo;
import com.fiply.football.MatchPeriod;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEvent;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.LeagueRepository;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonKickoffSpan;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FootballApiImplCompetitionsTest {

    @Mock
    LeagueRepository leagueRepository;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixtureEventRepository fixtureEventRepository;

    @Mock
    PlayerRepository playerRepository;

    @Mock
    StandingRepository standingRepository;

    @Mock
    PlayerStatisticRepository playerStatisticRepository;

    @Mock
    TeamRepository teamRepository;



    @Mock
    FixtureFormAssembler formAssembler;

    private FootballApiImpl api() {
        return new FootballApiImpl(leagueRepository, seasonRepository, fixtureRepository,
                fixtureEventRepository, playerRepository, standingRepository, playerStatisticRepository,
                teamRepository,
                mock(CompetitionBracket.class), mock(SeasonOutcomes.class), mock(CompetitionPlayers.class),
                mock(MatchDetails.class),
                formAssembler, MediaUrlsTest.passThrough(), null, new SeasonLabels(Set.of(1L, 4L, 9L)),
                "Europe/Warsaw", Set.of());
    }

    private static League league(long apiId, String name) {
        return League.fromApi(apiId, name, "League", "logo", "Hiszpania", "ES", "flag");
    }

    @Test
    void theShootOutComesAfterExtraTimeInTheOrderTheKicksWereTaken() {
        League league = league(45L, "FA Cup");
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-08-01"), LocalDate.parse("2027-05-30"), true);
        Fixture fixture = Fixture.fromApi(1062L, season, Team.fromApi(1L, "Leeds", "LEE", null, null),
                Team.fromApi(2L, "Wolves", "WOL", null, null), OffsetDateTime.parse("2027-01-10T15:00:00Z"), "3rd Round");
        when(fixtureRepository.findDetailedByApiId(1062L)).thenReturn(Optional.of(fixture));
        when(fixtureEventRepository.findByFixture(fixture)).thenReturn(List.of(
                FixtureEvent.fromApi(fixture, 120, null, 1L, 11L, "First kick", null, null, "Goal", "Penalty", "Penalty Shootout"),
                FixtureEvent.fromApi(fixture, 105, null, 2L, 21L, "Extra time", null, null, "Goal", "Normal Goal", null),
                FixtureEvent.fromApi(fixture, 120, null, 2L, 22L, "Second kick", null, null, "Goal", "Missed Penalty", "Penalty Shootout"),
                FixtureEvent.fromApi(fixture, 10, null, 1L, 12L, "Opener", null, null, "Goal", "Normal Goal", null)));

        List<FixtureEventInfo> timeline = api().fixtureEvents(1062L).orElseThrow();

        assertThat(timeline).extracting(FixtureEventInfo::playerName)
                .containsExactly("Opener", "Extra time", "First kick", "Second kick");
        assertThat(timeline).extracting(FixtureEventInfo::period).containsExactly(
                MatchPeriod.FIRST_HALF, MatchPeriod.EXTRA_TIME, MatchPeriod.PENALTIES, MatchPeriod.PENALTIES);
    }

    @Test
    void seasonMarketsCloseAtTheFirstWhistleNotAtMidnightOfTheStartDate() {
        League league = league(140L, "La liga");
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-08-15"), LocalDate.parse("2027-05-25"), true);
        OffsetDateTime firstWhistle = OffsetDateTime.parse("2026-08-15T19:00:00+02:00");
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(140L)).thenReturn(Optional.of(season));
        when(fixtureRepository.findKickoffSpans(List.of(season)))
                .thenReturn(List.of(new SeasonKickoffSpan(season.getId(), firstWhistle, firstWhistle, 0L)));

        assertThat(api().currentSeason(140L).orElseThrow().startsAt()).isEqualTo(firstWhistle);
    }

    @Test
    void aKickoffOnAnotherDayIsNotTheFirstWhistleSoTheStartDateStandsIn() {
        League league = league(140L, "La liga");
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-08-15"), LocalDate.parse("2027-05-25"), true);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(140L)).thenReturn(Optional.of(season));
        OffsetDateTime laterKickoff = OffsetDateTime.parse("2026-09-20T19:00:00+02:00");
        when(fixtureRepository.findKickoffSpans(List.of(season)))
                .thenReturn(List.of(new SeasonKickoffSpan(season.getId(), laterKickoff, laterKickoff, 0L)));

        assertThat(api().currentSeason(140L).orElseThrow().startsAt())
                .as("the sync began mid-season, so the oldest match we hold is not the first one")
                .isEqualTo(OffsetDateTime.parse("2026-08-15T00:00:00+02:00"));
    }

    @Test
    void withNoFixtureSyncedYetTheStartDateStandsIn() {
        League league = league(140L, "La liga");
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-08-15"), LocalDate.parse("2027-05-25"), true);
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(140L)).thenReturn(Optional.of(season));

        assertThat(api().currentSeason(140L).orElseThrow().startsAt())
                .isEqualTo(OffsetDateTime.parse("2026-08-15T00:00:00+02:00"));
    }

    @Test
    void competitions_labelsCrossYearSeason() {
        League league = league(1001L, "La liga");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(league));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of(
                Season.fromApi(league, 2026, LocalDate.parse("2026-08-15"), LocalDate.parse("2027-05-25"), true)));

        CompetitionInfo competition = api().competitions().getFirst();

        assertThat(competition.seasonYear()).isEqualTo(2026);
        assertThat(competition.seasonLabel()).isEqualTo("26/27");
    }

    @Test
    void competitions_labelsCalendarYearSeasonWithPlainYear() {
        League league = league(1001L, "Mock League A");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(league));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of(
                Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true)));

        CompetitionInfo competition = api().competitions().getFirst();

        assertThat(competition.seasonLabel()).isEqualTo("2026");
    }

    @Test
    void competitions_labelsASummerTournamentWithItsOwnYear() {
        League league = league(1L, "World Cup");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(league));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of(
                Season.fromApi(league, 2026, LocalDate.parse("2026-06-11"), LocalDate.parse("2026-07-19"), true)));

        assertThat(api().competitions().getFirst().seasonLabel())
                .as("a national-team tournament is named by its year, World Cup 2026, never by a club season")
                .isEqualTo("2026");
    }

    @Test
    void competitions_aTournamentWhoseSeasonOpensWithItsQualifiersKeepsItsOwnYear() {
        League league = league(4L, "Euro Championship");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(league));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of(
                Season.fromApi(league, 2020, LocalDate.parse("2019-03-21"), LocalDate.parse("2021-07-11"), true)));

        assertThat(api().competitions().getFirst().seasonLabel())
                .as("the provider opens Euro 2020 with the qualifiers of 2019 and closes it with the final of "
                        + "2021, which is a tournament with its own year and not a club season")
                .isEqualTo("2020");
    }

    @Test
    void competitions_aWinterTournamentKeepsItsOwnYear() {
        League league = league(1L, "World Cup");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(league));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of(
                Season.fromApi(league, 2022, LocalDate.parse("2022-11-20"), LocalDate.parse("2022-12-18"), true)));

        assertThat(api().competitions().getFirst().seasonLabel())
                .as("the World Cup in Qatar started in November, which made an autumn club season of it")
                .isEqualTo("2022");
    }

    @Test
    void competitions_aSpringToAutumnLeagueKeepsItsPlainYear() {
        League league = league(253L, "Major League Soccer");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(league));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of(
                Season.fromApi(league, 2026, LocalDate.parse("2026-02-21"), LocalDate.parse("2026-11-07"), true)));

        assertThat(api().competitions().getFirst().seasonLabel())
                .as("a league played within one calendar year is not a summer tournament")
                .isEqualTo("2026");
    }

    @Test
    void competitions_anAutumnStartWhoseLaterRoundsAreNotScheduledYetHasTwoYears() {
        League conference = league(848L, "UEFA Europa Conference League");
        League nations = league(5L, "UEFA Nations League");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(conference, nations));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of(
                Season.fromApi(conference, 2026, LocalDate.parse("2026-07-07"), LocalDate.parse("2026-12-17"), true),
                Season.fromApi(nations, 2026, LocalDate.parse("2026-09-24"), LocalDate.parse("2026-11-17"), true)));

        assertThat(api().competitions()).extracting(CompetitionInfo::seasonLabel)
                .as("the provider ends the season at its last scheduled fixture, so before the knockout draw "
                        + "an autumn start still reads as one calendar year")
                .containsExactly("26/27", "26/27");
    }

    @Test
    void competitions_flagsOnlyTheConfiguredNationalTeamTournaments() {
        League worldCup = league(1L, "World Cup");
        League nations = league(5L, "UEFA Nations League");
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(worldCup, nations));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of());

        FootballApiImpl api = new FootballApiImpl(leagueRepository, seasonRepository, fixtureRepository,
                fixtureEventRepository, playerRepository, standingRepository, playerStatisticRepository,
                teamRepository,
                mock(CompetitionBracket.class), mock(SeasonOutcomes.class), mock(CompetitionPlayers.class),
                mock(MatchDetails.class),
                formAssembler, MediaUrlsTest.passThrough(), null, new SeasonLabels(Set.of(1L, 4L)),
                "Europe/Warsaw", Set.of());

        assertThat(api.competitions()).extracting(CompetitionInfo::nationalTeamTournament)
                .containsExactly(true, false);
    }

    @Test
    void competitions_leagueWithoutCurrentSeason_hasNullSeasonFields() {
        when(leagueRepository.findAllByOrderByCountryNameAscNameAsc()).thenReturn(List.of(league(1002L, "Puchar")));
        when(seasonRepository.findCurrentWithLeague()).thenReturn(List.of());

        CompetitionInfo competition = api().competitions().getFirst();

        assertThat(competition.seasonYear()).isNull();
        assertThat(competition.seasonLabel()).isNull();
        assertThat(competition.name()).isEqualTo("Puchar");
    }
}
