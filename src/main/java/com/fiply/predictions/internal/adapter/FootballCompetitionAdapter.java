package com.fiply.predictions.internal.adapter;

import com.fiply.football.FootballApi;
import com.fiply.football.SeasonInfo;
import com.fiply.football.SeasonOutcome;
import com.fiply.predictions.internal.port.CompetitionPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.SeasonMarketType;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class FootballCompetitionAdapter implements CompetitionPort {

    private final FootballApi footballApi;

    @Override
    public Optional<SeasonView> currentSeason(long leagueApiId) {
        return footballApi.currentSeason(leagueApiId).map(FootballCompetitionAdapter::toView);
    }

    @Override
    public Optional<SeasonView> season(long leagueApiId, int seasonYear) {
        return footballApi.season(leagueApiId, seasonYear).map(FootballCompetitionAdapter::toView);
    }

    @Override
    public Map<CompetitionSeason, SeasonView> seasons(Collection<CompetitionSeason> seasons) {
        return footballApi.seasons(seasons).stream()
                .collect(Collectors.toMap(season -> new CompetitionSeason(season.leagueApiId(), season.year()),
                        FootballCompetitionAdapter::toView, (first, second) -> first));
    }

    @Override
    public List<CompetitionSeasonView> currentSeasons() {
        return footballApi.currentSeasons().stream()
                .map(season -> new CompetitionSeasonView(season.leagueApiId(), toView(season)))
                .toList();
    }

    @Override
    public List<CompetitionRef> competitions() {
        return footballApi.competitions().stream()
                .map(competition -> new CompetitionRef(competition.apiId(), competition.name(), competition.logo()))
                .toList();
    }

    @Override
    public Set<Long> seasonTeamApiIds(long leagueApiId) {
        return footballApi.seasonTeamApiIds(leagueApiId);
    }

    @Override
    public Set<Long> seasonPlayerApiIds(long leagueApiId) {
        return footballApi.seasonPlayerApiIds(leagueApiId);
    }

    @Override
    public Map<Long, CandidateRef> teamRefs(Collection<Long> teamApiIds) {
        return toRefs(footballApi.teamRefs(teamApiIds));
    }

    @Override
    public Map<Long, CandidateRef> playerRefs(long leagueApiId, Collection<Long> playerApiIds) {
        return toRefs(footballApi.playerRefs(leagueApiId, playerApiIds));
    }

    @Override
    public PlayerPastSeason playerPastSeason(long leagueApiId, Collection<Long> playerApiIds) {
        com.fiply.football.PlayerPastSeason past = playerApiIds.isEmpty()
                ? com.fiply.football.PlayerPastSeason.none()
                : footballApi.playerPastSeason(leagueApiId, playerApiIds);
        return new PlayerPastSeason(past.label(), past.figures().entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> new PastFigures(
                                entry.getValue().goals(),
                                entry.getValue().assists(),
                                entry.getValue().cleanSheets()))));
    }

    private static Map<Long, CandidateRef> toRefs(Map<Long, com.fiply.football.CandidateRef> refs) {
        return refs.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        entry -> new CandidateRef(
                                entry.getValue().apiId(),
                                entry.getValue().name(),
                                entry.getValue().imageUrl(),
                                entry.getValue().shirtNumber(),
                                entry.getValue().kit())));
    }

    @Override
    public Optional<SeasonOutcomeView> finishedSeasonOutcome(long leagueApiId, int seasonYear) {
        return footballApi.finishedSeasonOutcome(leagueApiId, seasonYear)
                .map(FootballCompetitionAdapter::toOutcomeView);
    }

    @Override
    public boolean seasonPlayedOut(long leagueApiId, int seasonYear) {
        return footballApi.seasonPlayedOut(leagueApiId, seasonYear);
    }

    private static SeasonOutcomeView toOutcomeView(SeasonOutcome outcome) {
        Map<SeasonMarketType, Set<Long>> winners = new EnumMap<>(SeasonMarketType.class);
        putIfPresent(winners, SeasonMarketType.COMPETITION_WINNER, outcome.winnerTeamApiId());
        putIfPresent(winners, SeasonMarketType.RUNNER_UP, outcome.runnerUpTeamApiId());
        putIfPresent(winners, SeasonMarketType.WORST_RELEGATED, outcome.relegatedTeamApiIds());
        putIfPresent(winners, SeasonMarketType.LEAGUE_PHASE_WINNER, outcome.leaguePhaseWinnerTeamApiId());
        putIfPresent(winners, SeasonMarketType.LEAGUE_PHASE_LAST, outcome.leaguePhaseLastTeamApiId());
        putIfPresent(winners, SeasonMarketType.TOP_SCORER, outcome.topScorerApiIds());
        putIfPresent(winners, SeasonMarketType.TOP_ASSISTS, outcome.topAssistsApiIds());
        putIfPresent(winners, SeasonMarketType.MOST_CLEAN_SHEETS_GK, outcome.mostCleanSheetsGoalkeeperApiIds());
        putIfPresent(winners, SeasonMarketType.MOST_CLEAN_SHEETS_DEF, outcome.mostCleanSheetsDefenderApiIds());
        return new SeasonOutcomeView(winners, outcome.decidedByFinal(), outcome.lastMatchDay());
    }

    private static void putIfPresent(Map<SeasonMarketType, Set<Long>> winners, SeasonMarketType type,
                                     Long candidateApiId) {
        if (candidateApiId != null) {
            winners.put(type, Set.of(candidateApiId));
        }
    }

    private static void putIfPresent(Map<SeasonMarketType, Set<Long>> winners, SeasonMarketType type,
                                     Set<Long> candidateApiIds) {
        if (!candidateApiIds.isEmpty()) {
            winners.put(type, Set.copyOf(candidateApiIds));
        }
    }

    private static SeasonView toView(SeasonInfo season) {
        return new SeasonView(season.year(), season.label(), season.startsAt(),
                season.singleTable(), season.relegationZone(), season.knockout(),
                season.decidedByFinal(), season.leaguePhaseStartsAt(), season.bracketStartsAt(),
                season.playOffsOver());
    }
}
