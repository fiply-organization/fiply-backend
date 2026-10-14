package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.common.GoalsDto;
import com.fiply.football.internal.client.dto.common.LeagueRef;
import com.fiply.football.internal.client.dto.fixture.FixtureDto;
import com.fiply.football.internal.client.exception.ApiFootballBackoffException;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.HeadToHeadPair;
import com.fiply.football.internal.domain.HeadToHeadPairRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamPair;
import com.fiply.football.internal.gateway.HeadToHeadApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HeadToHeadSyncServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-10-14T12:00:00Z");
    private static final TeamPair PAIR = TeamPair.of(2002L, 2001L);

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    HeadToHeadPairRepository pairRepository;

    @Mock
    HeadToHeadApiClient headToHeadApiClient;

    @Mock
    HeadToHeadSyncWriter writer;

    private HeadToHeadSyncService service;
    private Season season;
    private Team barcelona;
    private Team real;

    @BeforeEach
    void setUp() {
        service = new HeadToHeadSyncService(
                new FootballSyncProperties(true, List.of(), null, null, null, null),
                fixtureRepository, pairRepository, headToHeadApiClient, writer,
                Clock.fixed(NOW.toInstant(), ZoneOffset.UTC));
        League league = League.fromApi(1001L, "La liga", "League", null, "Hiszpania", "ES", null);
        season = Season.fromApi(league, 2026, LocalDate.parse("2026-08-01"), LocalDate.parse("2027-05-31"), true);
        barcelona = Team.fromApi(2001L, "FC Barcelona", "FCB", null, null);
        real = Team.fromApi(2002L, "Real Madryt", "REA", null, null);
    }

    private Fixture upcoming(long apiId, Team home, Team away) {
        return Fixture.fromApi(apiId, season, home, away, NOW.plusHours(20), "Regular Season - 9");
    }

    @Test
    void bothOrdersOfAPairCostOneRequest() {
        when(fixtureRepository.findHeadToHeadCandidates(eq(NOW), eq(NOW.plus(HeadToHeadSyncService.LOOKAHEAD)), any()))
                .thenReturn(List.of(upcoming(1L, barcelona, real), upcoming(2L, real, barcelona)));
        when(pairRepository.findByTeams(PAIR)).thenReturn(Optional.empty());
        when(headToHeadApiClient.lastMeetings(PAIR, HeadToHeadSyncService.PROVIDER_LAST)).thenReturn(List.of());

        service.syncHeadToHead();

        verify(headToHeadApiClient, times(1)).lastMeetings(any(), anyInt());
        verify(writer).replaceMeetings(PAIR, List.of(), NOW);
    }

    @Test
    void aPairFetchedWithinTheRefreshWindowIsLeftAlone() {
        when(fixtureRepository.findHeadToHeadCandidates(any(), any(), any()))
                .thenReturn(List.of(upcoming(1L, barcelona, real)));
        when(pairRepository.findByTeams(PAIR)).thenReturn(Optional.of(HeadToHeadPair.of(PAIR, NOW.minusDays(2))));

        service.syncHeadToHead();

        verify(headToHeadApiClient, never()).lastMeetings(any(), anyInt());
    }

    @Test
    void aStalePairIsFetchedAgain() {
        when(fixtureRepository.findHeadToHeadCandidates(any(), any(), any()))
                .thenReturn(List.of(upcoming(1L, barcelona, real)));
        when(pairRepository.findByTeams(PAIR)).thenReturn(Optional.of(HeadToHeadPair.of(PAIR, NOW.minusDays(8))));
        when(headToHeadApiClient.lastMeetings(PAIR, HeadToHeadSyncService.PROVIDER_LAST)).thenReturn(List.of());

        service.syncHeadToHead();

        verify(writer).replaceMeetings(PAIR, List.of(), NOW);
    }

    @Test
    void aBackoffStopsTheRunInsteadOfHammeringTheProvider() {
        Team atletico = Team.fromApi(2003L, "Atletico", "ATM", null, null);
        when(fixtureRepository.findHeadToHeadCandidates(any(), any(), any()))
                .thenReturn(List.of(upcoming(1L, barcelona, real), upcoming(2L, atletico, real)));
        when(pairRepository.findByTeams(any())).thenReturn(Optional.empty());
        when(headToHeadApiClient.lastMeetings(PAIR, HeadToHeadSyncService.PROVIDER_LAST))
                .thenThrow(new ApiFootballBackoffException("rate limited"));

        service.syncHeadToHead();

        verify(headToHeadApiClient, times(1)).lastMeetings(any(), anyInt());
        verify(writer, never()).replaceMeetings(any(), any(), any());
    }

    private static FixtureDto meeting(long apiId, String shortStatus, String leagueName, long homeApiId, long awayApiId) {
        return new FixtureDto(
                new FixtureDto.Fixture(apiId, null, null, NOW.minusDays(apiId), null, null, null,
                        new FixtureDto.Status(null, shortStatus, 90, null)),
                new LeagueRef(140L, leagueName, null, null, null, 2025, null),
                new FixtureDto.Teams(new FixtureDto.Team(homeApiId, "home", null, null),
                        new FixtureDto.Team(awayApiId, "away", null, null)),
                new GoalsDto(1, 0),
                null);
    }

    @Test
    void onlyFinishedCompetitiveMeetingsOfThisPairAreKept() {
        assertThat(HeadToHeadSyncWriter.counts(meeting(1L, "FT", "La Liga", 2001L, 2002L), PAIR)).isTrue();
        assertThat(HeadToHeadSyncWriter.counts(meeting(2L, "PEN", "Copa del Rey", 2002L, 2001L), PAIR)).isTrue();
        assertThat(HeadToHeadSyncWriter.counts(meeting(3L, "FT", "Friendlies Clubs", 2001L, 2002L), PAIR))
                .as("friendlies are left out").isFalse();
        assertThat(HeadToHeadSyncWriter.counts(meeting(4L, "NS", "La Liga", 2001L, 2002L), PAIR))
                .as("a meeting not yet played").isFalse();
        assertThat(HeadToHeadSyncWriter.counts(meeting(5L, "PST", "La Liga", 2001L, 2002L), PAIR)).isFalse();
        assertThat(HeadToHeadSyncWriter.counts(meeting(6L, "FT", "La Liga", 2001L, 2003L), PAIR))
                .as("another pair").isFalse();
    }
}
