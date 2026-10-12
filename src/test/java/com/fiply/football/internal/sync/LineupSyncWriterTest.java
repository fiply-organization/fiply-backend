package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureLineupPlayer;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LineupSyncWriterTest {

    private static final long FIXTURE_API_ID = 9001L;

    @Mock
    FixtureLineupRepository lineupRepository;

    @Mock
    FixtureRepository fixtureRepository;

    @Mock
    TeamRepository teamRepository;

    private LineupSyncWriter writer;
    private Fixture fixture;
    private Team home;

    @BeforeEach
    void setUp() {
        writer = new LineupSyncWriter(lineupRepository, fixtureRepository, teamRepository);
        League league = League.fromApi(1001L, "Mock League", "League", null, "Mockland", "MK", null);
        Season season = Season.fromApi(league, 2026, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-12-31"), true);
        home = Team.fromApi(2001L, "Mock United", "MUN", null, null);
        Team away = Team.fromApi(2002L, "Mock City", "MCI", null, null);
        fixture = Fixture.fromApi(FIXTURE_API_ID, season, home, away,
                OffsetDateTime.parse("2026-07-05T14:00:00+00:00"), "Regular Season - 5");
    }

    private static LineupDto lineupDto() {
        return new LineupDto(
                new LineupDto.Team(2001L, "Mock United", null, null),
                "4-3-3",
                List.of(slot(7001L, "Garcia", 1, "G", "1:1"), slot(7002L, "Lewandowski", 9, "F", "4:2")),
                List.of(slot(7003L, "Torres", 11, "F", null)),
                new LineupDto.Coach(5001L, "Hansi Flick", "coach.png"));
    }

    private static LineupDto.PlayerSlot slot(long id, String name, Integer number, String pos, String grid) {
        return new LineupDto.PlayerSlot(new LineupDto.PlayerSlot.Player(id, name, number, pos, grid));
    }

    @Test
    void upsertLineups_storesStartersSubstitutesAndCoach() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup created = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.empty());
        when(lineupRepository.save(any(FixtureLineup.class))).thenReturn(created);

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        assertThat(created.getFormation()).isEqualTo("4-3-3");
        assertThat(created.getCoachName()).isEqualTo("Hansi Flick");
        assertThat(created.getPlayers()).hasSize(3);
        assertThat(created.getPlayers()).filteredOn(FixtureLineupPlayer::isStarter).hasSize(2);
        assertThat(created.getPlayers()).filteredOn(player -> !player.isStarter())
                .singleElement()
                .extracting(FixtureLineupPlayer::getPlayerName).isEqualTo("Torres");
    }

    @Test
    void upsertLineups_replacesPreviousSquadOnRerun() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.of(home));
        FixtureLineup existing = FixtureLineup.fromApi(fixture, home);
        when(lineupRepository.findByFixtureAndTeam(fixture, home)).thenReturn(Optional.of(existing));

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));
        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository, never()).save(any());
        assertThat(existing.getPlayers()).hasSize(3);
    }

    @Test
    void upsertLineups_skipsWhenFixtureIsNotSynced() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.empty());

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository, never()).save(any());
    }

    @Test
    void upsertLineups_skipsRowsForUnsyncedTeams() {
        when(fixtureRepository.findDetailedByApiId(FIXTURE_API_ID)).thenReturn(Optional.of(fixture));
        when(teamRepository.findByApiId(2001L)).thenReturn(Optional.empty());

        writer.upsertLineups(FIXTURE_API_ID, List.of(lineupDto()));

        verify(lineupRepository, never()).save(any());
    }
}
