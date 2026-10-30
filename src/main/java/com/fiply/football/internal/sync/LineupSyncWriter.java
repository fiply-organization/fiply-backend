package com.fiply.football.internal.sync;

import com.fiply.football.internal.client.dto.fixture.LineupDto;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureLineup;
import com.fiply.football.internal.domain.FixtureLineupPlayer;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.KitColors;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
class LineupSyncWriter {

    private final FixtureLineupRepository lineupRepository;
    private final FixtureRepository fixtureRepository;
    private final TeamRepository teamRepository;
    private final Clock clock;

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

    @Transactional
    public void recordKits(long fixtureApiId, List<LineupDto> dtos) {
        Map<Long, LineupDto> byTeam = dtos.stream()
                .filter(dto -> dto.team() != null && dto.team().id() != null)
                .collect(Collectors.toMap(dto -> dto.team().id(), Function.identity(), (first, second) -> first));
        OffsetDateTime now = OffsetDateTime.now(clock);
        for (FixtureLineup lineup : lineupRepository.findByFixtureApiId(fixtureApiId)) {
            LineupDto dto = byTeam.get(lineup.getTeam().getApiId());
            recordKit(lineup, dto == null ? null : dto.team().colors(), now);
        }
    }

    private static void recordKit(FixtureLineup lineup, LineupDto.Colors colors, OffsetDateTime now) {
        KitColors outfield = colors == null ? null : kitOf(colors.player());
        KitColors goalkeeper = colors == null ? null : kitOf(colors.goalkeeper());
        lineup.recordKit(outfield != null ? outfield : lineup.outfieldKit(),
                goalkeeper != null ? goalkeeper : lineup.goalkeeperKit(), now);
    }

    private static KitColors kitOf(LineupDto.Kit kit) {
        return kit == null ? null : KitColors.fromProvider(kit.primary(), kit.number(), kit.border());
    }

    private void upsertTeamLineup(Fixture fixture, LineupDto dto) {
        if (dto.team() == null || dto.team().id() == null || !hasPlayers(dto)) {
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
        recordKit(lineup, dto.team().colors(), OffsetDateTime.now(clock));

        List<FixtureLineupPlayer> players = new ArrayList<>();
        players.addAll(toPlayers(lineup, dto.startXI(), true));
        players.addAll(toPlayers(lineup, dto.substitutes(), false));
        replacePlayers(lineup, oncePerPlayer(fixture, dto.team().id(), players));
    }

    private static boolean hasPlayers(LineupDto dto) {
        return (dto.startXI() != null && !dto.startXI().isEmpty())
                || (dto.substitutes() != null && !dto.substitutes().isEmpty());
    }

    private void replacePlayers(FixtureLineup lineup, List<FixtureLineupPlayer> players) {
        if (slotsOf(lineup.getPlayers()).equals(slotsOf(players))) {
            return;
        }
        if (!lineup.getPlayers().isEmpty()) {
            lineup.clearPlayers();
            lineupRepository.flush();
        }
        lineup.addPlayers(players);
    }

    private static Map<Slot, Long> slotsOf(List<FixtureLineupPlayer> players) {
        return players.stream().collect(Collectors.groupingBy(Slot::of, Collectors.counting()));
    }

    private record Slot(Long playerApiId, String name, Integer shirtNumber, String position, String grid,
                        boolean starter) {

        static Slot of(FixtureLineupPlayer player) {
            return new Slot(player.getPlayerApiId(), player.getPlayerName(), player.getShirtNumber(),
                    player.getPosition(), player.getGrid(), player.isStarter());
        }
    }

    private static List<FixtureLineupPlayer> oncePerPlayer(Fixture fixture, long teamApiId,
                                                           List<FixtureLineupPlayer> players) {
        Set<Long> seen = new HashSet<>();
        List<FixtureLineupPlayer> unique = new ArrayList<>();
        for (FixtureLineupPlayer player : players) {
            if (player.getPlayerApiId() == null || seen.add(player.getPlayerApiId())) {
                unique.add(player);
            } else {
                log.warn("Lineup of fixture apiId={} team apiId={} lists player apiId={} twice, keeping the first",
                        fixture.getApiId(), teamApiId, player.getPlayerApiId());
            }
        }
        return unique;
    }

    private List<FixtureLineupPlayer> toPlayers(FixtureLineup lineup, List<LineupDto.PlayerSlot> slots, boolean starter) {
        if (slots == null) {
            return List.of();
        }
        return slots.stream()
                .map(LineupDto.PlayerSlot::player)
                .filter(Objects::nonNull)
                .map(player -> FixtureLineupPlayer.fromApi(lineup, player.id(), player.name(),
                        player.number(), player.pos(), player.grid(), starter))
                .toList();
    }
}
