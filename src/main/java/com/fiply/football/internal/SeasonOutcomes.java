package com.fiply.football.internal;

import com.fiply.football.QualificationZone;
import com.fiply.football.SeasonOutcome;
import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.PlayerSeasonTotal;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.SeasonTableShape;
import com.fiply.football.internal.domain.Standing;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.football.internal.sync.SeasonProgress;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Component
class SeasonOutcomes {

    private final SeasonRepository seasonRepository;
    private final StandingRepository standingRepository;
    private final FixtureRepository fixtureRepository;
    private final PlayerStatisticRepository playerStatisticRepository;
    private final Clock clock;
    private final ZoneId displayZone;
    private final Set<Long> knockoutLeagueApiIds;

    SeasonOutcomes(SeasonRepository seasonRepository, StandingRepository standingRepository,
                   FixtureRepository fixtureRepository, PlayerStatisticRepository playerStatisticRepository,
                   Clock clock, @Value("${app.display-zone:Europe/Warsaw}") String displayZone,
                   @Value("${app.football.knockout-league-ids:}") Set<Long> knockoutLeagueApiIds) {
        this.seasonRepository = seasonRepository;
        this.standingRepository = standingRepository;
        this.fixtureRepository = fixtureRepository;
        this.playerStatisticRepository = playerStatisticRepository;
        this.clock = clock;
        this.displayZone = ZoneId.of(displayZone);
        this.knockoutLeagueApiIds = Set.copyOf(knockoutLeagueApiIds);
    }

    Optional<SeasonOutcome> finished(long leagueApiId, int seasonYear) {
        return seasonRepository.findByLeague_ApiIdAndYear(leagueApiId, seasonYear)
                .filter(this::hasEnded)
                .map(season -> {
                    SeasonTableShape shape = standingRepository.findTableShapes(List.of(season)).stream().findFirst().orElse(null);
                    List<Standing> table = standingRepository.findBySeasonOrderByRank(season);
                    boolean singleTable = shape != null && shape.singleTable();
                    Fixture decider = finalOf(season);
                    boolean decidedByFinal = CompetitionFormat.isDecidedByFinal(season.getLeague(), knockoutLeagueApiIds);
                    boolean leaguePhase = singleTable && CompetitionFormat.hasLeaguePhase(season.getLeague(), knockoutLeagueApiIds);
                    return new SeasonOutcome(
                            leagueApiId,
                            seasonYear,
                            seasonWinner(leagueApiId, season, decider, table, singleTable, decidedByFinal),
                            seasonRunnerUp(decider, table, singleTable, decidedByFinal),
                            relegated(table, singleTable && shape.relegationZone()),
                            leaguePhase && !table.isEmpty() ? table.getFirst().getTeam().getApiId() : null,
                            leaguePhase && !table.isEmpty() ? table.getLast().getTeam().getApiId() : null,
                            leaders(playerStatisticRepository.findSeasonGoalTotals(season)),
                            leaders(playerStatisticRepository.findSeasonAssistTotals(season)),
                            leaders(playerStatisticRepository.findSeasonCleanSheetTotals(season, Positions.GOALKEEPER)),
                            leaders(playerStatisticRepository.findSeasonCleanSheetTotals(season, Positions.DEFENDER)),
                            decidedByFinal,
                            lastMatchDay(season));
                });
    }

    private Fixture finalOf(Season season) {
        return CompetitionFormat.playedFinal(fixtureRepository, season).orElse(null);
    }

    private Long seasonWinner(long leagueApiId, Season season, Fixture decider, List<Standing> table,
                              boolean singleTable, boolean decidedByFinal) {
        if (decider != null) {
            Long winner = decider.winnerTeamApiId();
            if (winner == null) {
                log.warn("Season {}/{} ended on a final that reports no winner, fixture apiId={}",
                        leagueApiId, season.getYear(), decider.getApiId());
            }
            return winner;
        }
        if (decidedByFinal) {
            log.warn("Season {}/{} is decided by a final we never synced, leaving its team markets unresolved",
                    leagueApiId, season.getYear());
            return null;
        }
        return singleTable && !table.isEmpty() ? table.getFirst().getTeam().getApiId() : null;
    }

    private static Long seasonRunnerUp(Fixture decider, List<Standing> table, boolean singleTable,
                                       boolean decidedByFinal) {
        if (decider != null) {
            return decider.loserTeamApiId();
        }
        return !decidedByFinal && singleTable && table.size() > 1
                ? table.get(1).getTeam().getApiId()
                : null;
    }

    private static Set<Long> relegated(List<Standing> table, boolean relegates) {
        if (!relegates || table.isEmpty()) {
            return Set.of();
        }
        Standing last = table.getLast();
        if (last.getZone() != QualificationZone.RELEGATION || last.getDescription() == null) {
            return Set.of(last.getTeam().getApiId());
        }
        return table.stream()
                .filter(row -> row.getZone() == QualificationZone.RELEGATION)
                .filter(row -> last.getDescription().equalsIgnoreCase(row.getDescription()))
                .map(row -> row.getTeam().getApiId())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static Set<Long> leaders(List<PlayerSeasonTotal> totals) {
        if (totals.isEmpty()) {
            return Set.of();
        }
        long top = totals.getFirst().total();
        return totals.stream()
                .takeWhile(row -> row.total() == top)
                .map(PlayerSeasonTotal::playerApiId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private LocalDate lastMatchDay(Season season) {
        LocalDate endDate = season.getEndDate();
        return fixtureRepository.findKickoffSpans(List.of(season)).stream()
                .map(span -> span.lastKickoff().atZoneSameInstant(displayZone).toLocalDate())
                .filter(lastKickoff -> lastKickoff.isAfter(endDate))
                .findFirst()
                .orElse(endDate);
    }

    boolean playedOut(long leagueApiId, int seasonYear) {
        return seasonRepository.findByLeague_ApiIdAndYear(leagueApiId, seasonYear)
                .filter(season -> fixtureRepository.existsBySeason(season) && allPlayed(season))
                .isPresent();
    }

    private boolean hasEnded(Season season) {
        return season.getEndDate() != null && season.getEndDate().isBefore(LocalDate.now(clock))
                && allPlayed(season);
    }

    private boolean allPlayed(Season season) {
        return (!CompetitionFormat.isDecidedByFinal(season.getLeague(), knockoutLeagueApiIds) || finalOf(season) != null)
                && !fixtureRepository.existsBySeasonAndStatusIn(season, SeasonProgress.STILL_TO_PLAY);
    }
}
