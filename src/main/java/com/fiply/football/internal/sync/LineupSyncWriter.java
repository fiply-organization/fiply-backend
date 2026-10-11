package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureLineupPlayer;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
class LineupSyncWriter {

    private final FixtureLineupRepository lineupRepository;
    private final FixtureRepository fixtureRepository;
    private final TeamRepository teamRepository;

    @Transactional
    public void upsertLineups(long fixtureApiId, List<LineupDto> dtos) {
        Optional<Fixture> fixture = fixtureRepository.findDetailedByApiId(fixtureApiId);
        if (fixture.isEmpty()) {
            log.warn("Lineups skipped, fixture apiId={} is not synced yet", fixtureApiId);
            return;
        }
        for (LineupDto dto : dtos) {
            upsertTeamLineup(fixture.get(), dto);
        }
    }

    private void upsertTeamLineup(Fixture fixture, LineupDto dto) {
        if (dto.team() == null || dto.team().id() == null) {
            return;
        }
        Optional<Team> team = teamRepository.findByApiId(dto.team().id());
        if (team.isEmpty()) {
            log.warn("Lineup row skipped, team apiId={} is not synced yet", dto.team().id());
            return;
        }
        FixtureLineup lineup = lineupRepository.findByFixtureAndTeam(fixture, team.get())
                .orElseGet(() -> lineupRepository.save(FixtureLineup.fromApi(fixture, team.get())));
        lineup.updateFromApi(
                dto.formation(),
                dto.coach() == null ? null : dto.coach().id(),
                dto.coach() == null ? null : dto.coach().name(),
                dto.coach() == null ? null : dto.coach().photo());

        List<FixtureLineupPlayer> players = new ArrayList<>();
        players.addAll(toPlayers(lineup, dto.startXI(), true));
        players.addAll(toPlayers(lineup, dto.substitutes(), false));
        lineup.replacePlayers(players);
    }

    private List<FixtureLineupPlayer> toPlayers(FixtureLineup lineup, List<LineupDto.PlayerSlot> slots, boolean starter) {
        if (slots == null) {
            return List.of();
        }
        return slots.stream()
                .map(LineupDto.PlayerSlot::player)
                .filter(player -> player != null && player.id() != null)
                .map(player -> FixtureLineupPlayer.fromApi(lineup, player.id(), player.name(),
                        player.number(), player.pos(), player.grid(), starter))
                .toList();
    }
}
