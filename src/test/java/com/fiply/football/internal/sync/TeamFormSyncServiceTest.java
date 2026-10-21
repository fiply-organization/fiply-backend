package com.fiply.football.internal.sync;

import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamFormSync;
import com.fiply.football.internal.domain.TeamFormSyncRepository;
import com.fiply.football.internal.gateway.TeamFormApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TeamFormSyncServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-21T12:00:00Z");
    private static final OffsetDateTime KICKOFF = NOW.plusHours(20);

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    TeamFormSyncRepository syncRepository;

    @Mock
    TeamFormApiClient teamFormApiClient;

    @Mock
    TeamFormSyncWriter writer;

    private TeamFormSyncService service;
    private Season season;
    private Team benfica;
    private Team barcelona;

    @BeforeEach
    void setUp() {
        service = new TeamFormSyncService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                fixtureRepository, syncRepository, teamFormApiClient, writer,
                Clock.fixed(NOW.toInstant(), ZoneOffset.UTC));
        League league = League.fromApi(2L, "UEFA Champions League", "Cup", null, "World", null, null);
        season = Season.fromApi(league, 2026, LocalDate.parse("2026-07-01"), LocalDate.parse("2027-05-31"), true);
        benfica = Team.fromApi(211L, "Benfica", "BEN", null, false);
        barcelona = Team.fromApi(529L, "Barcelona", "BAR", null, false);
    }

    private Fixture upcoming(Team home, Team away) {
        return Fixture.fromApi(9001L, season, home, away, KICKOFF, "League Stage - 3");
    }

    private List<Fixture> playedEvery(int days, int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(i -> Fixture.fromApi(8000L + i, season, barcelona, benfica,
                        KICKOFF.minusDays((long) days * i), "Regular Season"))
                .toList();
    }

    private void ownMatches(Team team, List<Fixture> matches) {
        when(fixtureRepository.findRecentByTeam(eq(team), eq(FixtureStatus.FINISHED), eq(KICKOFF), any(Limit.class)))
                .thenReturn(matches);
    }

    @Test
    void onlyATeamWhoseOwnMatchesFallShortIsFetched() {
        when(fixtureRepository.findHeadToHeadCandidates(eq(NOW), eq(NOW.plus(TeamFormSyncService.LOOKAHEAD)), any()))
                .thenReturn(List.of(upcoming(benfica, barcelona)));
        when(syncRepository.findByTeamApiId(anyLong())).thenReturn(Optional.empty());
        ownMatches(benfica, playedEvery(28, 5));
        ownMatches(barcelona, playedEvery(4, 5));
        when(teamFormApiClient.lastMatches(211L, TeamFormSyncService.PROVIDER_LAST)).thenReturn(List.of());

        service.syncTeamForm();

        verify(teamFormApiClient, times(1)).lastMatches(anyLong(), anyInt());
        verify(writer).replaceMatches(211L, List.of(), NOW);
    }

    @Test
    void aTeamWithFewerThanFiveOwnMatchesIsFetched() {
        when(fixtureRepository.findHeadToHeadCandidates(any(), any(), any()))
                .thenReturn(List.of(upcoming(benfica, barcelona)));
        when(syncRepository.findByTeamApiId(anyLong())).thenReturn(Optional.empty());
        ownMatches(benfica, playedEvery(4, 5));
        ownMatches(barcelona, playedEvery(4, 3));
        when(teamFormApiClient.lastMatches(529L, TeamFormSyncService.PROVIDER_LAST)).thenReturn(List.of());

        service.syncTeamForm();

        verify(writer).replaceMatches(529L, List.of(), NOW);
        verify(teamFormApiClient, never()).lastMatches(eq(211L), anyInt());
    }

    @Test
    void aTeamFetchedWithinTheRefreshWindowIsLeftAlone() {
        when(fixtureRepository.findHeadToHeadCandidates(any(), any(), any()))
                .thenReturn(List.of(upcoming(benfica, barcelona)));
        when(syncRepository.findByTeamApiId(211L)).thenReturn(Optional.of(TeamFormSync.of(211L, NOW.minusHours(6))));
        when(syncRepository.findByTeamApiId(529L)).thenReturn(Optional.empty());
        ownMatches(barcelona, playedEvery(4, 5));

        service.syncTeamForm();

        verify(teamFormApiClient, never()).lastMatches(anyLong(), anyInt());
    }

    @Test
    void aBackoffStopsTheRunInsteadOfHammeringTheProvider() {
        when(fixtureRepository.findHeadToHeadCandidates(any(), any(), any()))
                .thenReturn(List.of(upcoming(benfica, barcelona)));
        when(syncRepository.findByTeamApiId(anyLong())).thenReturn(Optional.empty());
        ownMatches(benfica, List.of());
        when(teamFormApiClient.lastMatches(211L, TeamFormSyncService.PROVIDER_LAST))
                .thenThrow(new ApiFootballBackoffException("rate limited"));

        service.syncTeamForm();

        verify(teamFormApiClient, times(1)).lastMatches(anyLong(), anyInt());
        verify(writer, never()).replaceMatches(anyLong(), any(), any());
    }

    private static FixtureDto match(long apiId, String shortStatus, String leagueName, long homeApiId, long awayApiId) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId, NOW.minusDays(apiId), new FixtureDto.Status(shortStatus, 90, null)),
                new LeagueRef(94L, leagueName, null, null, null, 2026, null),
                new FixtureDto.Teams(new FixtureDto.Team(homeApiId, "home", null, null),
                        new FixtureDto.Team(awayApiId, "away", null, null)),
                new GoalsDto(1, 0),
                null);
    }

    @Test
    void onlyFinishedCompetitiveMatchesOfTheTeamAreKept() {
        assertThat(TeamFormSyncWriter.counts(match(1L, "FT", "Primeira Liga", 211L, 212L), 211L)).isTrue();
        assertThat(TeamFormSyncWriter.counts(match(2L, "AET", "Taca de Portugal", 213L, 211L), 211L)).isTrue();
        assertThat(TeamFormSyncWriter.counts(match(3L, "FT", "Friendlies Clubs", 211L, 212L), 211L)).isFalse();
        assertThat(TeamFormSyncWriter.counts(match(4L, "NS", "Primeira Liga", 211L, 212L), 211L)).isFalse();
        assertThat(TeamFormSyncWriter.counts(match(5L, "PST", "Primeira Liga", 211L, 212L), 211L)).isFalse();
        assertThat(TeamFormSyncWriter.counts(match(6L, "FT", "Primeira Liga", 212L, 213L), 211L)).isFalse();
    }
}
