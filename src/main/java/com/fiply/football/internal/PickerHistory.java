package com.fiply.football.internal;

import com.fiply.football.KnockoutRound;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.TeamCandidate;
import com.fiply.football.internal.domain.FixtureLineupRepository;
import com.fiply.football.internal.domain.PlayerPastTotals;
import com.fiply.football.internal.domain.PlayerStatisticRepository;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import com.fiply.football.internal.domain.SeasonTeamResult;
import com.fiply.football.internal.domain.SeasonTeamResultRepository;
import com.fiply.football.internal.domain.Standing;
import com.fiply.football.internal.domain.StandingRepository;
import com.fiply.shared.game.SeasonMarketType;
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

    private static final int QUALIFYING = -1;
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
        boolean cleanSheetsKnown = previous.isCleanSheetsCounted();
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

    static String metricFor(SeasonMarketType market, Season previous) {
        if (market == null) {
            return "GOALS_AND_ASSISTS";
        }
        return switch (market) {
            case TOP_SCORER -> "GOALS";
            case TOP_ASSISTS -> "ASSISTS";
            case MOST_CLEAN_SHEETS_GK, MOST_CLEAN_SHEETS_DEF ->
                    previous.isCleanSheetsCounted() ? "CLEAN_SHEETS" : "CLEAN_SHEETS_UNKNOWN";
            case COMPETITION_WINNER, RUNNER_UP, WORST_RELEGATED, LEAGUE_PHASE_WINNER, LEAGUE_PHASE_LAST ->
                    throw new IllegalArgumentException(market + " is a team market, so it has no player candidates");
        };
    }

    static List<TeamCandidate> orderTeams(List<TeamCandidate> teams, SeasonMarketType market, boolean decidedByFinal) {
        boolean byPlaceFirst = !decidedByFinal
                || market == SeasonMarketType.LEAGUE_PHASE_WINNER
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
        if ("QUALIFYING".equals(stage)) {
            return QUALIFYING;
        }
        try {
            KnockoutRound round = KnockoutRound.valueOf(stage);
            return round == KnockoutRound.OTHER ? EARLY_ROUND : round.ordinal() + EARLY_ROUND + 1;
        } catch (IllegalArgumentException tableStage) {
            return TABLE_STAGE;
        }
    }


    private static Integer intOrNull(Long value) {
        return value == null ? null : value.intValue();
    }
}
