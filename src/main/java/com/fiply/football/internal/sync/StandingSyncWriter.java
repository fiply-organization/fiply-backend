package com.fiply.football.internal.sync;

import com.fiply.football.QualificationZone;
import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.Standing;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.domain.Team;
import com.fiply.football.internal.domain.TeamRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

@Component
@RequiredArgsConstructor
@Slf4j
class StandingSyncWriter {

    private final StandingRepository standingRepository;
    private final TeamRepository teamRepository;

    @Transactional
    public void upsertStandings(Season season, List<StandingsResponseDto.Standing> rows) {
        for (StandingsResponseDto.Standing row : rows) {
            if (row.team() == null || row.team().id() == null) {
                log.warn("Standings row skipped, the provider sent it without a team");
                continue;
            }
            Optional<Team> team = teamRepository.findByApiId(row.team().id());
            if (team.isEmpty()) {
                log.warn("Standings row skipped, team apiId={} is not synced yet", row.team().id());
                continue;
            }
            Optional<Standing> existing = standingRepository.findBySeasonAndTeam(season, team.get());
            Standing standing = existing.orElseGet(() -> Standing.fromApi(season, team.get()));
            standing.updateFromApi(
                    value(row.rank()),
                    row.group(),
                    stat(row, StandingsResponseDto.Standing.Stats::played),
                    stat(row, StandingsResponseDto.Standing.Stats::win),
                    stat(row, StandingsResponseDto.Standing.Stats::draw),
                    stat(row, StandingsResponseDto.Standing.Stats::lose),
                    goalsFor(row),
                    goalsAgainst(row),
                    value(row.goalsDiff()),
                    value(row.points()),
                    row.form(),
                    QualificationZone.fromDescription(row.description()),
                    row.description());
            if (existing.isEmpty()) {
                standingRepository.save(standing);
            }
        }
    }

    private static int value(Integer raw) {
        return raw == null ? 0 : raw;
    }

    private static int stat(StandingsResponseDto.Standing row,
                            Function<StandingsResponseDto.Standing.Stats, Integer> getter) {
        return row.all() == null ? 0 : value(getter.apply(row.all()));
    }

    private static int goalsFor(StandingsResponseDto.Standing row) {
        if (row.all() == null || row.all().goals() == null) {
            return 0;
        }
        return value(row.all().goals().forGoals());
    }

    private static int goalsAgainst(StandingsResponseDto.Standing row) {
        if (row.all() == null || row.all().goals() == null) {
            return 0;
        }
        return value(row.all().goals().against());
    }
}
