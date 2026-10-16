package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.league.LeagueDto;
import com.fiply.football.internal.client.dto.league.SeasonDto;
import com.fiply.football.internal.client.dto.player.SquadDto;
import com.fiply.football.internal.client.dto.team.TeamDto;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.SquadMemberRepository;
import com.fiply.football.internal.gateway.LeagueApiClient;
import com.fiply.football.internal.gateway.SquadApiClient;
import com.fiply.football.internal.gateway.TeamApiClient;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReferenceSyncServiceTest {

    private static final long LEAGUE = 1001L;
    private static final long OTHER_LEAGUE = 1002L;

    @Mock
    FootballSyncProperties properties;

    @Mock
    LeagueApiClient leagueApiClient;

    @Mock
    TeamApiClient teamApiClient;

    @Mock
    SquadApiClient squadApiClient;

    @Mock
    SquadMemberRepository squadMemberRepository;

    @Mock
    ReferenceSyncWriter writer;

    @Mock
    SeasonRepository seasonRepository;

    @Mock
    SeasonProgress seasonProgress;

    @Mock
    LockProvider lockProvider;

    @Mock
    SimpleLock lock;

    private ReferenceSyncService service() {
        return new ReferenceSyncService(properties, leagueApiClient, teamApiClient, squadApiClient,
                squadMemberRepository, seasonRepository, seasonProgress, writer, null, null);
    }

    private static LeagueDto league(List<SeasonDto> seasons) {
        return new LeagueDto(new LeagueDto.League(LEAGUE, "Mock League", "League", null), null, seasons);
    }

    private static SeasonDto season(int year, Boolean current) {
        return new SeasonDto(year, null, null, current, null);
    }

    private static TeamDto team(long apiId) {
        return new TeamDto(new TeamDto.Team(apiId, "Team " + apiId, null, null, null));
    }

    private void enabledFor(Long... leagues) {
        when(properties.isEnabled()).thenReturn(true);
        when(properties.leagueApiIds()).thenReturn(List.of(leagues));
    }

    @Test
    void syncIsSkippedEntirelyWhenTurnedOff() {
        when(properties.isEnabled()).thenReturn(false);

        service().syncAll();

        verify(leagueApiClient, never()).leagueById(anyLong());
    }

    @Test
    void aLeagueTheProviderDoesNotKnowSkipsItsTeams() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.empty());

        service().syncAll();

        verify(writer, never()).upsertLeagueWithSeasons(any());
        verify(teamApiClient, never()).teamsByLeagueSeason(anyLong(), anyInt());
    }

    private void leagueWithTwoTeams() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.of(league(List.of(season(2026, true)))));
        when(teamApiClient.teamsByLeagueSeason(LEAGUE, 2026)).thenReturn(List.of(team(2001L), team(2002L)));
    }

    @Test
    void aRestartDoesNotRefetchSquadsWeAlreadyHave() {
        leagueWithTwoTeams();
        when(squadMemberRepository.existsByTeam_ApiId(anyLong())).thenReturn(true);

        service().onApplicationReady();

        verify(squadApiClient, never()).squadByTeam(anyLong());
    }

    @Test
    void aFirstBootStillFetchesEverySquad() {
        leagueWithTwoTeams();
        when(squadMemberRepository.existsByTeam_ApiId(anyLong())).thenReturn(false);
        when(squadApiClient.squadByTeam(anyLong())).thenReturn(Optional.empty());

        service().onApplicationReady();

        verify(squadApiClient).squadByTeam(2001L);
        verify(squadApiClient).squadByTeam(2002L);
    }

    private Season currentSeason() {
        Season current = Season.fromApi(League.fromApi(LEAGUE, "Mock League", "League", null, "Mockland", null, null),
                2026, null, null, true);
        when(seasonRepository.findByLeague_ApiIdAndYear(LEAGUE, 2026)).thenReturn(Optional.of(current));
        return current;
    }

    @Test
    void theDailySyncRefreshesTheSquadsOfTeamsThatStillHaveAMatchToPlay() {
        leagueWithTwoTeams();
        Season current = currentSeason();
        when(seasonProgress.teamsStillToPlay(current)).thenReturn(Set.of(2001L));
        when(squadMemberRepository.existsByTeam_ApiId(2002L)).thenReturn(true);
        when(squadApiClient.squadByTeam(2001L)).thenReturn(Optional.empty());

        service().syncAll();

        verify(squadApiClient).squadByTeam(2001L);
        verify(squadApiClient, never()).squadByTeam(2002L);
    }

    @Test
    void theDailySyncStillFetchesASquadWeNeverHadForATeamWithNothingLeftToPlay() {
        leagueWithTwoTeams();
        Season current = currentSeason();
        when(seasonProgress.teamsStillToPlay(current)).thenReturn(Set.of());
        when(squadMemberRepository.existsByTeam_ApiId(2001L)).thenReturn(true);
        when(squadMemberRepository.existsByTeam_ApiId(2002L)).thenReturn(false);
        when(squadApiClient.squadByTeam(2002L)).thenReturn(Optional.empty());

        service().syncAll();

        verify(squadApiClient, never()).squadByTeam(2001L);
        verify(squadApiClient).squadByTeam(2002L);
    }

    @Test
    void anAdminRefreshReloadsEverySquadWhetherTheTeamStillPlaysOrNot() {
        leagueWithTwoTeams();
        when(lockProvider.lock(any())).thenReturn(Optional.of(lock));
        when(squadApiClient.squadByTeam(anyLong())).thenReturn(Optional.empty());

        new ReferenceSyncService(properties, leagueApiClient, teamApiClient, squadApiClient, squadMemberRepository,
                seasonRepository, seasonProgress, writer, lockProvider, Clock.systemUTC()).refreshSquadsNow();

        verify(squadApiClient).squadByTeam(2001L);
        verify(squadApiClient).squadByTeam(2002L);
        verify(seasonProgress, never()).teamsStillToPlay(any());
        verify(lock).unlock();
    }

    @Test
    void aLeagueWithoutSeasonsIsStoredButItsTeamsAreNotFetched() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.of(league(List.of())));

        service().syncAll();

        verify(writer).upsertLeagueWithSeasons(any());
        verify(teamApiClient, never()).teamsByLeagueSeason(anyLong(), anyInt());
    }

    @Test
    void theSeasonMarkedCurrentWinsOverTheLatestYear() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.of(league(List.of(
                season(2025, true), season(2026, false)))));
        when(teamApiClient.teamsByLeagueSeason(LEAGUE, 2025)).thenReturn(List.of());

        service().syncAll();

        verify(teamApiClient).teamsByLeagueSeason(LEAGUE, 2025);
    }

    @Test
    void withoutACurrentFlagTheLatestSeasonIsUsed() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.of(league(List.of(
                season(2024, false), season(2026, false), season(2025, null)))));
        when(teamApiClient.teamsByLeagueSeason(LEAGUE, 2026)).thenReturn(List.of());

        service().syncAll();

        verify(teamApiClient).teamsByLeagueSeason(LEAGUE, 2026);
    }

    @Test
    void everyTeamOfTheSeasonHasItsSquadFetched() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.of(league(List.of(season(2026, true)))));
        when(teamApiClient.teamsByLeagueSeason(LEAGUE, 2026)).thenReturn(List.of(team(2001L), team(2002L)));
        when(squadApiClient.squadByTeam(anyLong())).thenReturn(Optional.empty());

        service().syncAll();

        verify(squadApiClient).squadByTeam(2001L);
        verify(squadApiClient).squadByTeam(2002L);
        verify(writer).upsertTeams(any());
    }

    @Test
    void aTeamWithoutAnIdIsSkippedRatherThanBlowingUpTheRun() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.of(league(List.of(season(2026, true)))));
        when(teamApiClient.teamsByLeagueSeason(LEAGUE, 2026))
                .thenReturn(List.of(new TeamDto(null), team(2002L)));
        when(squadApiClient.squadByTeam(2002L)).thenReturn(Optional.empty());

        service().syncAll();

        verify(squadApiClient).squadByTeam(2002L);
    }

    @Test
    void hittingTheRateLimitStopsTheWholeRun() {
        enabledFor(LEAGUE, OTHER_LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenThrow(new ApiFootballRateLimitException("429"));

        service().syncAll();

        verify(leagueApiClient, never()).leagueById(OTHER_LEAGUE);
    }

    @Test
    void oneLeagueFailingDoesNotStopTheOthers() {
        enabledFor(LEAGUE, OTHER_LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenThrow(new ApiFootballException("boom"));
        when(leagueApiClient.leagueById(OTHER_LEAGUE)).thenReturn(Optional.of(league(List.of(season(2026, true)))));
        when(teamApiClient.teamsByLeagueSeason(OTHER_LEAGUE, 2026)).thenReturn(List.of());

        service().syncAll();

        verify(writer).upsertLeagueWithSeasons(any());
    }

    @Test
    void aSquadThatCameBackIsStored() {
        enabledFor(LEAGUE);
        when(leagueApiClient.leagueById(LEAGUE)).thenReturn(Optional.of(league(List.of(season(2026, true)))));
        when(teamApiClient.teamsByLeagueSeason(LEAGUE, 2026)).thenReturn(List.of(team(2001L)));
        SquadDto squad = new SquadDto(null, List.of());
        when(squadApiClient.squadByTeam(2001L)).thenReturn(Optional.of(squad));

        service().syncAll();

        verify(writer).upsertSquad(eq(squad));
    }
}
