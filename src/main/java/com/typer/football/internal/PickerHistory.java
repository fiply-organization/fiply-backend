package com.typer.football.internal;

import com.typer.football.KnockoutRound;
import com.typer.football.PlayerCandidate;
import com.typer.football.TeamCandidate;
import com.typer.football.internal.domain.FixtureLineupRepository;
import com.typer.football.internal.domain.PlayerPastTotals;
import com.typer.football.internal.domain.PlayerStatisticRepository;
import com.typer.football.internal.domain.Season;
import com.typer.football.internal.domain.SeasonRepository;
import com.typer.football.internal.domain.SeasonTeamResult;
import com.typer.football.internal.domain.SeasonTeamResultRepository;
import com.typer.football.internal.domain.Standing;
import com.typer.football.internal.domain.StandingRepository;
import com.typer.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class PickerHistory {

    private static final int TABLE_STAGE = 0;
    private static final int EARLY_ROUND = 1;

    private final SeasonRepository seasonRepository;
    private final PlayerStatisticRepository playerStatisticRepository;
    private final StandingRepository standingRepository;
    private final SeasonTeamResultRepository resultRepository;
    private final FixtureLineupRepository lineupRepository;

    Optional<Season> previousOf(long leagueApiId) {
        return seasonRepository.findByLeague_ApiIdAndCurrentTrue(leagueApiId)
                .flatMap(current -> seasonRepository
                        .findFirstByLeague_ApiIdAndYearLessThanOrderByYearDesc(leagueApiId, current.getYear()))
                .filter(Season::isHistorySynced);
    }

    Map<Long, PlayerCandidate.PastFigures> playerFigures(Season previous, Collection<Long> playerApiIds) {
        if (playerApiIds.isEmpty()) {
            return Map.of();
        }
        boolean cleanSheetsKnown = previous.isCleanSheetsCounted() || lineupRepository.existsByFixture_Season(previous);
        return playerStatisticRepository.pastTotals(previous, playerApiIds).stream()
                .collect(Collectors.toMap(PlayerPastTotals::playerApiId, totals -> new PlayerCandidate.PastFigures(
                        intOrNull(totals.goals()),
                        intOrNull(totals.assists()),
                        cleanSheetsKnown ? intOrNull(totals.cleanSheets()) : null)));
    }

    Map<Long, TeamCandidate.PastResult> teamResults(Season previous) {
        Map<Long, Integer> places = new HashMap<>();
        for (Standing standing : standingRepository.findBySeasonOrderByRank(previous)) {
            places.putIfAbsent(standing.getTeam().getApiId(), standing.getRank());
        }
        Map<Long, SeasonTeamResult> stages = resultRepository.findBySeason(previous).stream()
                .collect(Collectors.toMap(SeasonTeamResult::getTeamApiId, Function.identity(), (first, second) -> first));
        Map<Long, TeamCandidate.PastResult> results = new HashMap<>();
        places.keySet().forEach(team -> results.put(team, pastResult(places.get(team), stages.get(team))));
        stages.keySet().forEach(team -> results.putIfAbsent(team, pastResult(places.get(team), stages.get(team))));
        return results;
    }

    private static TeamCandidate.PastResult pastResult(Integer place, SeasonTeamResult stage) {
        return new TeamCandidate.PastResult(
                place,
                stage == null ? null : stage.getStage(),
                stage == null ? null : stage.getStageLabel(),
                stage == null ? null : stage.getFinalPlace());
    }

    static List<PlayerCandidate> orderPlayers(List<PlayerCandidate> inCurrentOrder, SeasonMarketType market,
                                              int size) {
        Function<PlayerCandidate.PastFigures, Integer> metric = playerMetric(market);
        Comparator<PlayerCandidate> byPast = Comparator.comparing(
                (PlayerCandidate candidate) -> candidate.previousSeason() == null ? null
                        : metric.apply(candidate.previousSeason()),
                Comparator.nullsLast(Comparator.reverseOrder()));
        return inCurrentOrder.stream()
                .sorted(byPast)
                .limit(size)
                .toList();
    }

    private static Function<PlayerCandidate.PastFigures, Integer> playerMetric(SeasonMarketType market) {
        if (market == null) {
            return figures -> figures.goals() == null && figures.assists() == null ? null
                    : known(figures.goals()) + known(figures.assists());
        }
        return switch (market) {
            case TOP_SCORER -> PlayerCandidate.PastFigures::goals;
            case TOP_ASSISTS -> PlayerCandidate.PastFigures::assists;
            case MOST_CLEAN_SHEETS_GK, MOST_CLEAN_SHEETS_DEF -> PlayerCandidate.PastFigures::cleanSheets;
            case COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED, LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST ->
                    figures -> null;
        };
    }

    static List<TeamCandidate> orderTeams(List<TeamCandidate> teams, SeasonMarketType market) {
        boolean byPlaceFirst = market == SeasonMarketType.LEAGUE_PHASE_WINNER
                || market == SeasonMarketType.LEAGUE_PHASE_LAST;
        Comparator<TeamCandidate.PastResult> strongestFirst = byPlaceFirst
                ? Comparator.comparing(TeamCandidate.PastResult::place, Comparator.nullsLast(Comparator.naturalOrder()))
                : Comparator.comparing(TeamCandidate.PastResult::finalPlace, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PickerHistory::stageDepth, Comparator.reverseOrder())
                        .thenComparing(TeamCandidate.PastResult::place, Comparator.nullsLast(Comparator.naturalOrder()));
        boolean weakestFirst = market == SeasonMarketType.WORST_RELEGATED
                || market == SeasonMarketType.LEAGUE_PHASE_LAST;
        Comparator<TeamCandidate> newcomersLast = Comparator.comparing(TeamCandidate::previousSeason,
                Comparator.nullsLast(strongestFirst));
        Comparator<TeamCandidate> order = weakestFirst ? newcomersLast.reversed() : newcomersLast;
        return teams.stream()
                .sorted(order.thenComparing(TeamCandidate::name, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    static int stageDepth(TeamCandidate.PastResult result) {
        String stage = result.stage();
        if (stage == null) {
            return TABLE_STAGE;
        }
        try {
            KnockoutRound round = KnockoutRound.valueOf(stage);
            return round == KnockoutRound.OTHER ? EARLY_ROUND : round.ordinal() + EARLY_ROUND + 1;
        } catch (IllegalArgumentException tableStage) {
            return TABLE_STAGE;
        }
    }

    private static int known(Integer value) {
        return value == null ? 0 : value;
    }

    private static Integer intOrNull(Long value) {
        return value == null ? null : value.intValue();
    }
}
