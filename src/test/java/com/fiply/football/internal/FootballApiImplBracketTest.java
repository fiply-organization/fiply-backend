package com.fiply.football.internal;

import com.fiply.football.BracketRound;
import com.fiply.football.BracketTie;
import com.fiply.football.BracketView;
import com.fiply.football.FixtureStatus;
import com.fiply.football.KnockoutRound;
import com.fiply.football.QualificationZone;
import com.fiply.football.StandingRow;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.FixtureSide;
import com.fiply.football.internal.domain.BracketPathRepository;
import com.fiply.football.internal.domain.FixtureStatisticRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.LeagueRepository;
import com.fiply.football.internal.domain.PlayerRepository;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.Standing;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import com.fiply.football.internal.domain.TeamSeasonKitRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FootballApiImplBracketTest {

    private static final long CUP = 1001L;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-05-30T12:00:00Z"), ZoneOffset.UTC);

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
    FixtureLineupRepository lineupRepository;
    @Mock
    FixtureStatisticRepository fixtureStatisticRepository;
    @Mock
    FixtureFormAssembler formAssembler;

    private FootballApiImpl api(Set<Long> knockoutLeagues) {
        return new FootballApiImpl(leagueRepository, seasonRepository, fixtureRepository,
                fixtureEventRepository, playerRepository, null, standingRepository, playerStatisticRepository,
                teamRepository, lineupRepository, fixtureStatisticRepository,
                new CompetitionBracket(fixtureRepository, mock(BracketPathRepository.class),
                        MediaUrlsTest.passThrough(), knockoutLeagues),
                new SeasonOutcomes(seasonRepository, standingRepository, fixtureRepository, playerStatisticRepository,
                        CLOCK, "Europe/Warsaw", knockoutLeagues),
                new CompetitionPlayers(playerStatisticRepository, null, lineupRepository, playerRepository, null,
                        new TeamKits(mock(TeamSeasonKitRepository.class)), MediaUrlsTest.passThrough(), true),
                formAssembler, MediaUrlsTest.passThrough(), null,
                new TeamKits(mock(TeamSeasonKitRepository.class)),
                "Europe/Warsaw", knockoutLeagues, Set.of(), true);
    }

    private static Team team(long apiId, String name, String code) {
        return Team.fromApi(apiId, name, code, "logo", null);
    }

    private static final Team BAR = team(2001L, "FC Barcelona", "BAR");
    private static final Team REA = team(2002L, "Real Madrid", "REA");
    private static final Team ATL = team(2003L, "Atletico", "ATL");
    private static final Team SEV = team(2004L, "Sevilla", "SEV");

    private static Season cupSeason(String type) {
        League league = League.fromApi(CUP, "Copa del Rey", type, "logo", "Hiszpania", "ES", "flag");
        return Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
    }

    private static Fixture played(long apiId, Season season, Team home, Team away, String round,
                                  String kickoff, int goalsHome, int goalsAway,
                                  Integer penaltyHome, Integer penaltyAway, FixtureSide winner) {
        Fixture fixture = Fixture.fromApi(apiId, season, home, away, OffsetDateTime.parse(kickoff), round);
        fixture.updateFromApi(OffsetDateTime.parse(kickoff), round, "FT", FixtureStatus.FINISHED, 90,
                goalsHome, goalsAway, goalsHome, goalsAway, penaltyHome, penaltyAway, winner);
        return fixture;
    }

    private static Fixture scheduled(long apiId, Season season, Team home, Team away, String round,
                                     String kickoff) {
        Fixture fixture = Fixture.fromApi(apiId, season, home, away, OffsetDateTime.parse(kickoff), round);
        fixture.updateFromApi(OffsetDateTime.parse(kickoff), round, "NS", FixtureStatus.UPCOMING, null,
                null, null, null, null, null, null, null);
        return fixture;
    }

    private void seasonWith(Season season, List<Fixture> fixtures) {
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(CUP)).thenReturn(Optional.of(season));
        when(fixtureRepository.findSeasonFixturesWithTeams(season)).thenReturn(fixtures);
    }

    @Test
    void aSingleMatchTieTakesItsWinnerFromTheProviderNotFromTheGoals() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(500L, season, BAR, REA, "Semi-finals", "2026-04-28T19:00:00Z", 0, 0, 3, 4, FixtureSide.AWAY)));

        BracketTie tie = api(Set.of()).bracket(CUP, null).rounds().getFirst().ties().getFirst();

        assertThat(tie.scoreHome()).isZero();
        assertThat(tie.scoreAway()).isZero();
        assertThat(tie.penaltyHome()).isEqualTo(3);
        assertThat(tie.winnerTeamApiId())
                .as("a goalless draw settled on penalties says nothing in its score, only in the flag")
                .isEqualTo(REA.getApiId());
        assertThat(tie.legs()).hasSize(1);
    }

    @Test
    void aTwoLeggedTieAddsTheLegsUpWithTheSecondOneTurnedAround() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(500L, season, BAR, REA, "Semi-finals", "2026-04-28T19:00:00Z", 3, 1, null, null, FixtureSide.HOME),
                played(501L, season, REA, BAR, "Semi-finals", "2026-05-05T19:00:00Z", 2, 1, null, null, FixtureSide.HOME)));

        BracketTie tie = api(Set.of()).bracket(CUP, null).rounds().getFirst().ties().getFirst();

        assertThat(tie.home().apiId()).as("the tie is written from the first leg's home side").isEqualTo(BAR.getApiId());
        assertThat(tie.scoreHome())
                .as("Barcelona scored three at home and one away, and the second leg is played the other "
                        + "way round, so a client adding the columns up would get this backwards")
                .isEqualTo(4);
        assertThat(tie.scoreAway()).isEqualTo(3);
        assertThat(tie.winnerTeamApiId()).isEqualTo(BAR.getApiId());
        assertThat(tie.legs()).hasSize(2);
        assertThat(tie.legs().getLast().homeTeamApiId())
                .as("each leg keeps its own sides, because the match screen needs them")
                .isEqualTo(REA.getApiId());
    }

    @Test
    void aTwoLeggedTieLevelOnAggregateGoesToTheShootOut() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(500L, season, BAR, REA, "Semi-finals", "2026-04-28T19:00:00Z", 1, 1, null, null, null),
                played(501L, season, REA, BAR, "Semi-finals", "2026-05-05T19:00:00Z", 1, 1, 5, 4, FixtureSide.HOME)));

        BracketTie tie = api(Set.of()).bracket(CUP, null).rounds().getFirst().ties().getFirst();

        assertThat(tie.scoreHome()).isEqualTo(2);
        assertThat(tie.scoreAway()).isEqualTo(2);
        assertThat(tie.penaltyHome())
                .as("the shoot-out belongs to the tie's home side, so the second leg's columns swap too")
                .isEqualTo(4);
        assertThat(tie.penaltyAway()).isEqualTo(5);
        assertThat(tie.winnerTeamApiId())
                .as("2:2 on aggregate is nobody going through until the shoot-out says so")
                .isEqualTo(REA.getApiId());
    }

    @Test
    void aTieWithALegStillToBePlayedHasNoWinnerYet() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(500L, season, BAR, REA, "Semi-finals", "2026-04-28T19:00:00Z", 3, 0, null, null, FixtureSide.HOME),
                scheduled(501L, season, REA, BAR, "Semi-finals", "2026-05-05T19:00:00Z")));

        BracketTie tie = api(Set.of()).bracket(CUP, null).rounds().getFirst().ties().getFirst();

        assertThat(tie.scoreHome()).as("the running aggregate is worth showing, the verdict is not").isEqualTo(3);
        assertThat(tie.winnerTeamApiId()).isNull();
    }

    @Test
    void roundsComeInTheOrderTheyWerePlayedAndCarryTheEdgesBetweenThem() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(500L, season, BAR, REA, "Semi-finals", "2026-04-28T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(501L, season, ATL, SEV, "Semi-finals", "2026-04-29T19:00:00Z", 0, 1, null, null, FixtureSide.AWAY),
                played(600L, season, BAR, SEV, "Final", "2026-05-20T19:00:00Z", 2, 1, null, null, FixtureSide.HOME)));

        BracketView bracket = api(Set.of()).bracket(CUP, null);

        assertThat(bracket.rounds()).extracting(BracketRound::code)
                .containsExactly(KnockoutRound.SEMI_FINALS, KnockoutRound.FINAL);
        assertThat(bracket.rounds()).extracting(BracketRound::order).containsExactly(0, 1);
        assertThat(bracket.rounds().getLast().ties().getFirst().feeders())
                .as("the final is fed by both semi-finals, which is the line a tree draws")
                .containsExactlyInAnyOrder(500L, 501L);
        assertThat(bracket.rounds().getFirst().ties().getFirst().feeders())
                .as("the first round we know about has nothing behind it")
                .isEmpty();
    }

    @Test
    void aLeaguePhaseIsNotPartOfTheBracketOfACompetitionThatPlaysBoth() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(400L, season, BAR, REA, "League Stage - 1", "2026-09-16T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(500L, season, BAR, ATL, "Round of 16", "2027-03-10T19:00:00Z", 2, 0, null, null, FixtureSide.HOME)));

        BracketView bracket = api(Set.of(CUP)).bracket(CUP, null);

        assertThat(bracket.rounds()).extracting(BracketRound::code).containsExactly(KnockoutRound.ROUND_OF_16);
    }

    @Test
    void aSeasonDecidedByAFinalHasNotEndedWhileItsFinalIsStillToBePlayed() {
        League league = League.fromApi(CUP, "UEFA Champions League", "Cup", "logo", "World", null, "flag");
        Season season = Season.fromApi(league, 2025, LocalDate.parse("2025-07-08"), LocalDate.parse("2026-01-28"), true);
        when(seasonRepository.findByLeague_ApiIdAndYear(CUP, 2025)).thenReturn(Optional.of(season));
        when(fixtureRepository.findFinishedFinalCandidates(season)).thenReturn(List.of());

        assertThat(api(Set.of(CUP)).finishedSeasonOutcome(CUP, 2025))
                .as("the provider ends the season on the last fixture it knows, which is the end of the league "
                        + "phase until the knockout draw, and settling the scorer markets there would be wrong")
                .isEmpty();
    }

    @Test
    void aCupKeepsItsEarlyRoundsEvenThoughWeCannotNameThem() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(300L, season, BAR, REA, "1st Round", "2026-01-10T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(500L, season, BAR, ATL, "Round of 16", "2026-03-10T19:00:00Z", 2, 0, null, null, FixtureSide.HOME)));

        BracketView bracket = api(Set.of()).bracket(CUP, null);

        assertThat(bracket.rounds()).extracting(BracketRound::code)
                .as("an early cup round has no rung on the ladder, but dropping it would lose real matches")
                .containsExactly(KnockoutRound.OTHER, KnockoutRound.ROUND_OF_16);
        assertThat(bracket.rounds().getFirst().label()).isEqualTo("1st Round");
    }

    @Test
    void aTournamentLeavesItsQualifiersOutOfTheBracket() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(100L, season, BAR, REA, "Qualifying Round - 1", "2019-03-21T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(200L, season, ATL, SEV, "Qualifying Play-offs Path A - Semi-Finals", "2020-10-08T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(201L, season, ATL, REA, "Qualifying Play-offs Path A - Final", "2020-11-12T19:00:00Z", 2, 1, null, null, FixtureSide.HOME),
                played(300L, season, BAR, ATL, "Group A - 1", "2021-06-11T19:00:00Z", 1, 1, null, null, null),
                played(400L, season, BAR, SEV, "Semi-finals", "2021-07-06T19:00:00Z", 2, 0, null, null, FixtureSide.HOME),
                played(500L, season, BAR, ATL, "Final", "2021-07-11T19:00:00Z", 1, 0, null, null, FixtureSide.HOME)));

        BracketView bracket = api(Set.of()).bracket(CUP, null);

        assertThat(bracket.rounds()).extracting(BracketRound::code)
                .as("the qualifying play-offs are named like semi-finals and a final, so letting them in would "
                        + "give the bracket two of each")
                .containsExactly(KnockoutRound.SEMI_FINALS, KnockoutRound.FINAL);
    }

    @Test
    void aQualifyingPlayOffBeforeTheLeaguePhaseIsNotTheKnockoutPlayOff() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(100L, season, BAR, REA, "Play-offs", "2026-08-19T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(200L, season, BAR, ATL, "League Stage - 1", "2026-09-16T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(300L, season, ATL, SEV, "Knockout Round Play-offs", "2027-02-17T19:00:00Z", 1, 0, null, null, FixtureSide.HOME)));

        BracketView bracket = api(Set.of(CUP)).bracket(CUP, null);

        assertThat(bracket.rounds()).extracting(BracketRound::label)
                .as("the provider calls both rounds play-offs and only the date tells them apart")
                .containsExactly("Knockout Round Play-offs");
    }

    @Test
    void theRoundOf32AfterALeaguePhaseIsTheKnockoutPlayOff() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(200L, season, BAR, ATL, "League Stage - 1", "2025-09-16T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(300L, season, ATL, SEV, "Round of 32", "2026-02-17T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(400L, season, BAR, ATL, "Round of 16", "2026-03-10T19:00:00Z", 2, 0, null, null, FixtureSide.HOME)));

        BracketView bracket = api(Set.of(CUP)).bracket(CUP, null);

        assertThat(bracket.rounds()).extracting(BracketRound::code)
                .as("places 9-24 play it, so it is the play-off however the provider names it")
                .containsExactly(KnockoutRound.PLAY_OFF, KnockoutRound.ROUND_OF_16);
        assertThat(bracket.rounds().getFirst().label()).isEqualTo("Round of 32");
    }

    @Test
    void aTournamentsRoundOf32StaysARoundOf32() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(300L, season, BAR, ATL, "Group A - 1", "2026-06-11T19:00:00Z", 1, 1, null, null, null),
                played(400L, season, BAR, SEV, "Round of 32", "2026-06-28T19:00:00Z", 2, 0, null, null, FixtureSide.HOME)));

        assertThat(api(Set.of()).bracket(CUP, null).rounds()).extracting(BracketRound::code)
                .containsExactly(KnockoutRound.ROUND_OF_32);
    }

    @Test
    void theFinalIsFedByTheSemiFinalsNotByTheThirdPlaceMatchPlayedBeforeIt() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(500L, season, BAR, REA, "Semi-finals", "2026-07-14T19:00:00Z", 1, 0, null, null, FixtureSide.HOME),
                played(501L, season, ATL, SEV, "Semi-finals", "2026-07-15T19:00:00Z", 0, 1, null, null, FixtureSide.AWAY),
                played(550L, season, REA, ATL, "3rd Place Final", "2026-07-18T19:00:00Z", 2, 1, null, null, FixtureSide.HOME),
                played(600L, season, BAR, SEV, "Final", "2026-07-19T19:00:00Z", 2, 1, null, null, FixtureSide.HOME)));

        BracketView bracket = api(Set.of()).bracket(CUP, null);

        assertThat(bracket.rounds()).extracting(BracketRound::code)
                .containsExactly(KnockoutRound.SEMI_FINALS, KnockoutRound.THIRD_PLACE, KnockoutRound.FINAL);
        assertThat(bracket.rounds().get(1).ties().getFirst().feeders()).containsExactlyInAnyOrder(500L, 501L);
        assertThat(bracket.rounds().getLast().ties().getFirst().feeders())
                .containsExactlyInAnyOrder(500L, 501L);
    }

    @Test
    void onceTheBracketIsDrawnAThirdPlacedTeamIsEitherThroughOrOut() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(300L, season, BAR, ATL, "Group A - 1", "2024-06-14T19:00:00Z", 1, 1, null, null, null),
                scheduled(400L, season, BAR, SEV, "Round of 16", "2024-06-29T19:00:00Z"),
                scheduled(401L, season, REA, VAL, "Round of 16", "2024-06-30T19:00:00Z")));
        when(standingRepository.findBySeasonOrderByRank(season)).thenReturn(List.of(
                standing(season, BAR, 1, "Group A", DIRECT), standing(season, ATL, 3, "Group A", THIRD),
                standing(season, REA, 1, "Group B", DIRECT), standing(season, SEV, 3, "Group B", THIRD),
                standing(season, VAL, 1, "Group C", DIRECT), standing(season, GIR, 3, "Group C", THIRD)));

        assertThat(api(Set.of()).standings(CUP, null))
                .extracting(row -> row.team().apiId(), StandingRow::zone)
                .containsExactly(
                        tuple(BAR.getApiId(), QualificationZone.KNOCKOUT_DIRECT),
                        tuple(ATL.getApiId(), QualificationZone.ELIMINATED),
                        tuple(REA.getApiId(), QualificationZone.KNOCKOUT_DIRECT),
                        tuple(SEV.getApiId(), QualificationZone.KNOCKOUT_DIRECT),
                        tuple(VAL.getApiId(), QualificationZone.KNOCKOUT_DIRECT),
                        tuple(GIR.getApiId(), QualificationZone.ELIMINATED));
    }

    @Test
    void aThirdPlacedTeamStaysInTheRaceUntilEverySideThroughIsInTheBracket() {
        Season season = cupSeason("Cup");
        seasonWith(season, List.of(
                played(300L, season, BAR, ATL, "Group A - 1", "2024-06-14T19:00:00Z", 1, 1, null, null, null),
                scheduled(400L, season, BAR, SEV, "Round of 16", "2024-06-29T19:00:00Z")));
        when(standingRepository.findBySeasonOrderByRank(season)).thenReturn(List.of(
                standing(season, BAR, 1, "Group A", DIRECT), standing(season, ATL, 3, "Group A", THIRD),
                standing(season, REA, 1, "Group B", DIRECT), standing(season, SEV, 3, "Group B", THIRD)));

        assertThat(api(Set.of()).standings(CUP, null))
                .as("REA's tie is not in yet, so ATL could still be the third it meets")
                .extracting(StandingRow::zone)
                .containsExactly(QualificationZone.KNOCKOUT_DIRECT, QualificationZone.BEST_THIRD,
                        QualificationZone.KNOCKOUT_DIRECT, QualificationZone.BEST_THIRD);
    }

    private static final Team VAL = team(2005L, "Valencia", "VAL");
    private static final Team GIR = team(2006L, "Girona", "GIR");
    private static final String DIRECT = "Promotion - Euro (Play Offs: 1/8-finals)";
    private static final String THIRD = "Ranking of third-placed teams";

    private static Standing standing(Season season, Team team, int rank, String group, String description) {
        Standing standing = Standing.fromApi(season, team);
        standing.updateFromApi(rank, group, 3, 1, 1, 1, 3, 3, 0, 4, "WDL", QualificationZone.NONE, description);
        return standing;
    }

    @Test
    void aCompetitionWithNoCurrentSeasonAnswersWithAnEmptyBracket() {
        when(seasonRepository.findByLeague_ApiIdAndCurrentTrue(CUP)).thenReturn(Optional.empty());

        BracketView bracket = api(Set.of()).bracket(CUP, null);

        assertThat(bracket.rounds()).isEmpty();
        assertThat(bracket.seasonYear()).isNull();
    }
}
