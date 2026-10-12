package com.fiply.football.internal.sync;

import com.fiply.football.QualificationZone;
import com.fiply.football.internal.client.dto.common.TeamRef;
import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Standing;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StandingSyncWriterTest {

    @Mock
    StandingRepository standingRepository;

    @Mock
    TeamRepository teamRepository;

    private StandingSyncWriter writer;
    private Season season;
    private Team team;

    @BeforeEach
    void setUp() {
        writer = new StandingSyncWriter(standingRepository, teamRepository);
        League league = League.fromApi(1001L, "Mock League", "League", null, "Mockland", "MK", null);
        season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        team = Team.fromApi(2001L, "Mock United", "MUN", null, null);
    }

    private static StandingsResponseDto.Standing row(String description) {
        return new StandingsResponseDto.Standing(
                1, new TeamRef(2001L, "Mock United", null), 42, 17, null, "WWDLW", null, description,
                new StandingsResponseDto.Standing.Stats(20, 13, 3, 4,
                        new StandingsResponseDto.Standing.Stats.Goals(35, 18)),
                null, null, null);
    }

    @Test
    void upsertStandings_createsRowAndDerivesTheZone() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(standingRepository.findBySeasonAndTeam(season, team)).thenReturn(Optional.empty());
        when(standingRepository.save(any(Standing.class))).thenAnswer(invocation -> invocation.getArgument(0));

        writer.upsertStandings(season, List.of(row("Promotion - Champions League (Group Stage: )")));

        ArgumentCaptor<Standing> captor = ArgumentCaptor.forClass(Standing.class);
        verify(standingRepository).save(captor.capture());
        Standing created = captor.getValue();
        assertThat(created.getRank()).isEqualTo(1);
        assertThat(created.getPoints()).isEqualTo(42);
        assertThat(created.getPlayed()).isEqualTo(20);
        assertThat(created.getWin()).isEqualTo(13);
        assertThat(created.getGoalsFor()).isEqualTo(35);
        assertThat(created.getGoalsAgainst()).isEqualTo(18);
        assertThat(created.getGoalsDiff()).isEqualTo(17);
        assertThat(created.getForm()).isEqualTo("WWDLW");
        assertThat(created.getZone()).isEqualTo(QualificationZone.CHAMPIONS_LEAGUE);
    }

    @Test
    void upsertStandings_newRowIsFullyPopulatedBeforeItIsPersisted() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(standingRepository.findBySeasonAndTeam(season, team)).thenReturn(Optional.empty());
        List<QualificationZone> zoneAtInsert = new ArrayList<>();
        when(standingRepository.save(any(Standing.class))).thenAnswer(invocation -> {
            zoneAtInsert.add(invocation.<Standing>getArgument(0).getZone());
            return invocation.getArgument(0);
        });

        writer.upsertStandings(season, List.of(row(null)));

        assertThat(zoneAtInsert)
                .as("zone is NOT NULL in the schema, so it has to be set before the insert, not after it")
                .containsExactly(QualificationZone.NONE);
    }

    @Test
    void upsertStandings_updatesExistingRowWithoutInserting() {
        Standing existing = Standing.fromApi(season, team);
        existing.updateFromApi(9, null, 1, 0, 0, 1, 0, 3, -3, 0, "L", QualificationZone.RELEGATION, "Relegation");
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(standingRepository.findBySeasonAndTeam(season, team)).thenReturn(Optional.of(existing));

        writer.upsertStandings(season, List.of(row(null)));

        verify(standingRepository, never()).save(any());
        assertThat(existing.getRank()).isEqualTo(1);
        assertThat(existing.getZone()).isEqualTo(QualificationZone.NONE);
    }

    @Test
    void upsertStandings_skipsRowsForTeamsThatAreNotSyncedYet() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.empty());

        writer.upsertStandings(season, List.of(row("Relegation")));

        verify(standingRepository, never()).save(any());
    }

    @Test
    void upsertStandings_missingStatsBlockFallsBackToZeros() {
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(team));
        when(standingRepository.findBySeasonAndTeam(season, team)).thenReturn(Optional.empty());
        when(standingRepository.save(any(Standing.class))).thenAnswer(invocation -> invocation.getArgument(0));
        StandingsResponseDto.Standing bare = new StandingsResponseDto.Standing(
                3, new TeamRef(2001L, "Mock United", null), null, null, "Group A", null, null, null,
                null, null, null, null);

        writer.upsertStandings(season, List.of(bare));

        ArgumentCaptor<Standing> captor = ArgumentCaptor.forClass(Standing.class);
        verify(standingRepository).save(captor.capture());
        Standing created = captor.getValue();
        assertThat(created.getRank()).isEqualTo(3);
        assertThat(created.getGroupLabel()).isEqualTo("Group A");
        assertThat(created.getPlayed()).isZero();
        assertThat(created.getPoints()).isZero();
        assertThat(created.getGoalsFor()).isZero();
    }
}
