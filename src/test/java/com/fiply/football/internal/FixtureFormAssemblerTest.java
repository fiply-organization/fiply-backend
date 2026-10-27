package com.fiply.football.internal;

import com.fiply.football.FixtureForm;
import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixturePredictionRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.HeadToHeadMatch;
import com.fiply.football.internal.domain.HeadToHeadPair;
import com.fiply.football.internal.domain.HeadToHeadRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamFormMatch;
import com.fiply.football.internal.domain.TeamFormMatchRepository;
import com.fiply.football.internal.domain.TeamFormSync;
import com.fiply.football.internal.domain.TeamPair;
import com.fiply.football.internal.domain.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureFormAssemblerTest {

    private static final OffsetDateTime KICKOFF = OffsetDateTime.parse("2026-07-06T18:00:00Z");

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    FixturePredictionRepository predictionRepository;

    @Mock
    HeadToHeadRepository headToHeadRepository;

    @Mock
    TeamFormMatchRepository teamFormMatchRepository;

    @Mock
    TeamRepository teamRepository;

    private FixtureFormAssembler assembler;
    private Season season;
    private Team home;
    private Team away;
    private Fixture upcoming;

    @BeforeEach
    void setUp() {
        assembler = new FixtureFormAssembler(fixtureRepository, predictionRepository, headToHeadRepository,
                teamFormMatchRepository, teamRepository, MediaUrlsTest.passThrough());
        League league = League.fromApi(1001L, "La liga", "League", "https://media.api-sports.io/football/leagues/140.png", "Hiszpania", "ES", null);
        season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        home = Team.fromApi(2001L, "FC Barcelona", "FCB", null, null);
        away = Team.fromApi(2002L, "Real Madryt", "REA", null, null);
        upcoming = Fixture.fromApi(9001L, season, home, away, KICKOFF, "Regular Season - 5");
    }

    private Fixture played(long apiId, Team homeTeam, Team awayTeam, int goalsHome, int goalsAway, String day) {
        Fixture fixture = Fixture.fromApi(apiId, season, homeTeam, awayTeam,
                OffsetDateTime.parse(day + "T18:00:00Z"), "Regular Season");
        fixture.updateFromApi(fixture.getKickoffAt(), "Regular Season", "FT", FixtureStatus.FINISHED,
                90, goalsHome, goalsAway, goalsHome, goalsAway, null, null, null);
        return fixture;
    }

    @Test
    void everythingIsCountedAsItStoodBeforeThisMatchKickedOff() {
        assembler.assemble(upcoming, null);

        verify(fixtureRepository, org.mockito.Mockito.atLeastOnce())
                .findRecentByTeam(eq(home), eq(FixtureStatus.FINISHED), eq(KICKOFF), any(Limit.class));
        verify(fixtureRepository)
                .findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), eq(KICKOFF), any(Limit.class));
    }

    @Test
    void assemble_buildsFormStringOldestFirstAndCountsStreaks() {
        when(fixtureRepository.findRecentByTeam(eq(home), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of(
                        played(1L, home, away, 2, 0, "2026-07-01"),
                        played(2L, away, home, 0, 1, "2026-06-24"),
                        played(3L, home, away, 1, 1, "2026-06-17")));
        when(fixtureRepository.findRecentByTeam(eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm form = assembler.assemble(upcoming, null);

        assertThat(form.home().form()).isEqualTo("DWW");
        assertThat(form.home().winStreak()).isEqualTo(2);
        assertThat(form.home().cleanSheetStreak()).isEqualTo(2);
        assertThat(form.home().goalsFor()).isEqualTo(4);
        assertThat(form.home().goalsAgainst()).isEqualTo(1);
        assertThat(form.potential()).isNull();
    }

    private Fixture finishedWithoutScore(long apiId, Team homeTeam, Team awayTeam, String day) {
        Fixture fixture = Fixture.fromApi(apiId, season, homeTeam, awayTeam,
                OffsetDateTime.parse(day + "T18:00:00Z"), "Regular Season");
        fixture.updateFromApi(fixture.getKickoffAt(), "Regular Season", "AWD", FixtureStatus.FINISHED,
                90, null, null, null, null, null, null, null);
        return fixture;
    }

    @Test
    void assemble_matchWithoutAKnownScoreShowsAsADashAndBreaksTheStreaks() {
        when(fixtureRepository.findRecentByTeam(eq(home), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of(
                        finishedWithoutScore(1L, home, away, "2026-07-01"),
                        played(2L, home, away, 2, 0, "2026-06-24"),
                        played(3L, away, home, 0, 1, "2026-06-17")));
        when(fixtureRepository.findRecentByTeam(eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm.TeamForm form = assembler.assemble(upcoming, null).home();

        assertThat(form.form())
                .as("one character per listed match, so the string cannot disagree with the streaks")
                .isEqualTo("WW-");
        assertThat(form.form()).hasSameSizeAs(form.recentMatches());
        assertThat(form.cleanSheetStreak()).isZero();
        assertThat(form.winStreak()).isZero();
        assertThat(form.goalsFor()).isEqualTo(3);
        assertThat(form.goalsAgainst()).isZero();
    }

    @Test
    void assemble_reportsResultsFromTheListedTeamPointOfView() {
        when(fixtureRepository.findRecentByTeam(eq(home), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of(played(2L, away, home, 3, 1, "2026-06-24")));
        when(fixtureRepository.findRecentByTeam(eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm.RecentMatch match = assembler.assemble(upcoming, null).home().recentMatches().getFirst();

        assertThat(match.playedAtHome()).isFalse();
        assertThat(match.goalsFor()).isEqualTo(1);
        assertThat(match.goalsAgainst()).isEqualTo(3);
        assertThat(match.outcome()).isEqualTo("L");
        assertThat(match.opponent().code()).isEqualTo("REA");
        assertThat(match.competitionName()).isEqualTo("La liga");
    }

    @Test
    void assemble_headToHeadCountsFromTheHomeSide() {
        when(fixtureRepository.findRecentByTeam(any(Team.class), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of(
                        played(1L, home, away, 2, 1, "2026-03-12"),
                        played(2L, away, home, 4, 0, "2025-10-26"),
                        played(3L, home, away, 2, 2, "2025-05-11")));
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm.HeadToHead h2h = assembler.assemble(upcoming, null).headToHead();

        assertThat(h2h.homeWins()).isEqualTo(1);
        assertThat(h2h.draws()).isEqualTo(1);
        assertThat(h2h.awayWins()).isEqualTo(1);
        assertThat(h2h.matches()).hasSize(3);
    }

    private HeadToHeadMatch fromProvider(long apiId, Team homeTeam, Team awayTeam, Integer goalsHome,
                                         Integer goalsAway, String day) {
        HeadToHeadPair pair = HeadToHeadPair.of(TeamPair.of(home.getApiId(), away.getApiId()), KICKOFF);
        return HeadToHeadMatch.of(pair, apiId, OffsetDateTime.parse(day + "T18:00:00Z"), 2L, "Copa del Rey", "https://media.api-sports.io/football/leagues/143.png",
                homeTeam.getApiId(), awayTeam.getApiId(), goalsHome, goalsAway);
    }

    @Test
    void assemble_headToHeadAddsEarlierSeasonsFromTheProviderWithoutDuplicates() {
        when(fixtureRepository.findRecentByTeam(any(Team.class), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of(played(1L, home, away, 2, 1, "2026-03-12")));
        when(headToHeadRepository.findMeetings(eq(2001L), eq(2002L), eq(KICKOFF), any(Limit.class)))
                .thenReturn(List.of(
                        fromProvider(1L, home, away, 2, 1, "2026-03-12"),
                        fromProvider(10L, away, home, 3, 0, "2025-10-26"),
                        fromProvider(11L, home, away, 1, 1, "2025-04-26"),
                        fromProvider(12L, away, home, 0, 2, "2024-12-21"),
                        fromProvider(13L, home, away, 4, 0, "2024-10-26"),
                        fromProvider(14L, away, home, 1, 0, "2024-04-21")));
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm.HeadToHead h2h = assembler.assemble(upcoming, null).headToHead();

        assertThat(h2h.matches()).extracting(FixtureForm.RecentMatch::fixtureApiId)
                .as("our own copy wins, newest first, five at most")
                .containsExactly(1L, 10L, 11L, 12L, 13L);
        assertThat(h2h.matches().getFirst().competitionName()).isEqualTo("La liga");
        assertThat(h2h.matches().getFirst().competitionLogo()).endsWith("/140.png");
        FixtureForm.RecentMatch awayAtHome = h2h.matches().get(1);
        assertThat(awayAtHome.playedAtHome()).isFalse();
        assertThat(awayAtHome.goalsFor()).isZero();
        assertThat(awayAtHome.outcome()).isEqualTo("L");
        assertThat(awayAtHome.opponent().code()).isEqualTo("REA");
        assertThat(awayAtHome.competitionName()).isEqualTo("Copa del Rey");
        assertThat(awayAtHome.competitionLogo()).endsWith("/143.png");
        assertThat(h2h.homeWins()).isEqualTo(3);
        assertThat(h2h.draws()).isEqualTo(1);
        assertThat(h2h.awayWins()).isEqualTo(1);
    }

    @Test
    void assemble_competitionFilterUsesTheNarrowedQueryForTheForm() {
        when(fixtureRepository.findRecentByTeamAndLeague(any(Team.class), eq(1001L), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm form = assembler.assemble(upcoming, 1001L);

        assertThat(form.home().recentMatches()).isEmpty();
        verify(fixtureRepository).findRecentByTeamAndLeague(eq(home), anyLong(), any(FixtureStatus.class), any(OffsetDateTime.class), any(Limit.class));
    }

    @Test
    void assemble_competitionChipsStayUnfilteredWhileTheFormNarrows() {
        when(fixtureRepository.findRecentByTeamAndLeague(any(Team.class), eq(1001L), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findRecentByTeam(eq(home), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of(played(1L, home, away, 2, 1, "2026-03-12")));
        when(fixtureRepository.findRecentByTeam(eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(fixtureRepository.findHeadToHead(eq(home), eq(away), eq(FixtureStatus.FINISHED), any(OffsetDateTime.class), any(Limit.class)))
                .thenReturn(List.of());
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm form = assembler.assemble(upcoming, 1001L);

        assertThat(form.home().recentMatches()).isEmpty();
        assertThat(form.availableCompetitions()).extracting(FixtureForm.CompetitionRef::apiId).containsExactly(1001L);
    }

    private TeamFormMatch formFromProvider(long apiId, long leagueApiId, String leagueName,
                                           TeamFormMatch.ProviderTeam homeTeam, TeamFormMatch.ProviderTeam awayTeam,
                                           Integer goalsHome, Integer goalsAway, String day) {
        return TeamFormMatch.of(TeamFormSync.of(home.getApiId(), KICKOFF), apiId,
                OffsetDateTime.parse(day + "T18:00:00Z"), leagueApiId, leagueName,
                "https://media.api-sports.io/football/leagues/" + leagueApiId + ".png",
                homeTeam, awayTeam, goalsHome, goalsAway);
    }

    private static TeamFormMatch.ProviderTeam providerTeam(Team team) {
        return new TeamFormMatch.ProviderTeam(team.getApiId(), team.getName(), team.getLogo());
    }

    @Test
    void assemble_formFillsFromTheProviderWhenOurOwnMatchesRunShort() {
        TeamFormMatch.ProviderTeam porto = new TeamFormMatch.ProviderTeam(3001L, "FC Porto", "porto.png");
        when(fixtureRepository.findRecentByTeam(eq(home), eq(FixtureStatus.FINISHED), eq(KICKOFF), any(Limit.class)))
                .thenReturn(List.of(played(1L, home, away, 2, 1, "2026-07-01")));
        when(teamFormMatchRepository.findRecent(eq(2001L), eq(KICKOFF), any(Limit.class)))
                .thenReturn(List.of(
                        formFromProvider(20L, 94L, "Primeira Liga", porto, providerTeam(home), 1, 3, "2026-07-03"),
                        formFromProvider(1L, 1001L, "La liga", providerTeam(home), providerTeam(away), 2, 1, "2026-07-01"),
                        formFromProvider(21L, 94L, "Primeira Liga", providerTeam(away), providerTeam(home), 0, 0, "2026-06-27"),
                        formFromProvider(22L, 94L, "Primeira Liga", providerTeam(home), porto, 2, 2, "2026-06-20"),
                        formFromProvider(23L, 94L, "Primeira Liga", porto, providerTeam(home), 1, 0, "2026-06-13"),
                        formFromProvider(24L, 94L, "Primeira Liga", providerTeam(home), porto, 5, 0, "2026-06-06")));
        when(fixtureRepository.findRecentByTeam(eq(away), eq(FixtureStatus.FINISHED), eq(KICKOFF), any(Limit.class)))
                .thenReturn(List.of());
        when(teamFormMatchRepository.findRecent(eq(2002L), eq(KICKOFF), any(Limit.class))).thenReturn(List.of());
        when(teamRepository.findByApiIdIn(any())).thenReturn(List.of(away));
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        FixtureForm form = assembler.assemble(upcoming, null);

        assertThat(form.home().recentMatches()).extracting(FixtureForm.RecentMatch::fixtureApiId)
                .as("our own copy wins, newest first, five at most")
                .containsExactly(20L, 1L, 21L, 22L, 23L);
        assertThat(form.home().form()).isEqualTo("LDDWW");
        assertThat(form.home().winStreak()).isEqualTo(2);
        FixtureForm.RecentMatch atPorto = form.home().recentMatches().getFirst();
        assertThat(atPorto.playedAtHome()).isFalse();
        assertThat(atPorto.goalsFor()).isEqualTo(3);
        assertThat(atPorto.opponent().name()).isEqualTo("FC Porto");
        assertThat(atPorto.opponent().code()).isNull();
        assertThat(atPorto.opponent().logo()).isEqualTo("porto.png");
        assertThat(atPorto.competitionName()).isEqualTo("Primeira Liga");
        assertThat(form.home().recentMatches().get(2).opponent().code())
                .as("an opponent we know is shown as we know it")
                .isEqualTo("REA");
        assertThat(form.availableCompetitions()).extracting(FixtureForm.CompetitionRef::apiId)
                .containsExactly(94L, 1001L);
    }

    @Test
    void assemble_competitionFilterNarrowsTheProviderMatchesToo() {
        TeamFormMatch.ProviderTeam porto = new TeamFormMatch.ProviderTeam(3001L, "FC Porto", "porto.png");
        when(teamFormMatchRepository.findRecent(eq(2001L), eq(KICKOFF), any(Limit.class)))
                .thenReturn(List.of(
                        formFromProvider(20L, 94L, "Primeira Liga", porto, providerTeam(home), 1, 3, "2026-07-03")));
        when(teamFormMatchRepository.findRecentInLeague(eq(2001L), eq(94L), eq(KICKOFF), any(Limit.class)))
                .thenReturn(List.of(
                        formFromProvider(20L, 94L, "Primeira Liga", porto, providerTeam(home), 1, 3, "2026-07-03")));
        when(predictionRepository.findByFixtureApiId(9001L)).thenReturn(Optional.empty());

        when(teamFormMatchRepository.findRecent(eq(2002L), eq(KICKOFF), any(Limit.class))).thenReturn(List.of());
        when(teamFormMatchRepository.findRecentInLeague(eq(2002L), eq(94L), eq(KICKOFF), any(Limit.class)))
                .thenReturn(List.of());

        FixtureForm form = assembler.assemble(upcoming, 94L);

        assertThat(form.home().recentMatches()).extracting(FixtureForm.RecentMatch::fixtureApiId)
                .containsExactly(20L);
        assertThat(form.away().recentMatches()).isEmpty();
        assertThat(form.availableCompetitions()).extracting(FixtureForm.CompetitionRef::apiId)
                .containsExactly(94L);
    }
}
