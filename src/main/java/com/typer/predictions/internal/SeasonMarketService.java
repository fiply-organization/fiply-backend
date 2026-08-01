package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PredictionResult;
import com.typer.predictions.internal.domain.SeasonMarketResult;
import com.typer.predictions.internal.domain.SeasonMarketResultRepository;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeasonMarketService {

    private final UserPredictionRepository predictionRepository;
    private final SeasonMarketResultRepository resultRepository;
    private final CompetitionPort competitionPort;
    private final CurrentUserPort currentUserPort;
    private final Clock clock;

    @Transactional(readOnly = true)
    public SeasonMarketView.Summary markets(long leagueApiId) {
        CompetitionPort.SeasonView season = competitionPort.currentSeason(leagueApiId)
                .orElseThrow(() -> new CompetitionNotFoundException(leagueApiId));
        UUID userId = currentUserPort.currentUserId();

        List<SeasonMarketType> offered = offeredTypes(season);
        Map<SeasonMarketType, UserPrediction> picks = picksOf(userId, leagueApiId, season.year());
        Map<SeasonMarketType, SeasonMarketResult> results = resultsOf(leagueApiId, season.year());
        SeasonMarketView.Status baseStatus = statusFor(season.firstKickoff());

        Names names = resolveNames(offered, picks, results);
        List<SeasonMarketView> markets = new ArrayList<>(offered.size());
        for (SeasonMarketType type : offered) {
            markets.add(toView(leagueApiId, season, type, baseStatus, picks.get(type), results.get(type), names));
        }
        return new SeasonMarketView.Summary(
                leagueApiId,
                season.year(),
                season.label(),
                picks.size(),
                offered.size(),
                season.firstKickoff(),
                List.copyOf(markets));
    }

    @Transactional(readOnly = true)
    public List<SeasonMarketRow> myCompetitions() {
        UUID userId = currentUserPort.currentUserId();
        Map<String, Long> placed = predictionRepository.findSeasonPicksByUser(userId).stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        prediction -> key(prediction.getLeagueApiId(), prediction.getSeasonYear()),
                        java.util.stream.Collectors.counting()));
        return competitionPort.currentSeasons().stream()
                .map(entry -> new SeasonMarketRow(
                        entry.leagueApiId(),
                        entry.season().year(),
                        entry.season().label(),
                        placed.getOrDefault(key(entry.leagueApiId(), entry.season().year()), 0L).intValue(),
                        offeredTypes(entry.season()).size(),
                        entry.season().firstKickoff()))
                .toList();
    }

    private static String key(Long leagueApiId, Integer seasonYear) {
        return leagueApiId + ":" + seasonYear;
    }

    List<SeasonMarketType> offeredTypes(CompetitionPort.SeasonView season) {
        return java.util.Arrays.stream(SeasonMarketType.values())
                .filter(type -> season.hasStandings() || !type.resolvedFromStandings())
                .toList();
    }

    Map<SeasonMarketType, UserPrediction> picksOf(UUID userId, long leagueApiId, int seasonYear) {
        Map<SeasonMarketType, UserPrediction> picks = new EnumMap<>(SeasonMarketType.class);
        predictionRepository.findByUserIdAndLeagueApiIdAndSeasonYear(userId, leagueApiId, seasonYear)
                .forEach(prediction -> picks.put(prediction.getMarketType(), prediction));
        return picks;
    }

    private Map<SeasonMarketType, SeasonMarketResult> resultsOf(long leagueApiId, int seasonYear) {
        Map<SeasonMarketType, SeasonMarketResult> results = new EnumMap<>(SeasonMarketType.class);
        resultRepository.findByLeagueApiIdAndSeasonYear(leagueApiId, seasonYear)
                .forEach(result -> results.put(result.getMarketType(), result));
        return results;
    }

    private SeasonMarketView.Status statusFor(OffsetDateTime deadline) {
        if (deadline == null || OffsetDateTime.now(clock).isBefore(deadline)) {
            return SeasonMarketView.Status.OPEN;
        }
        return SeasonMarketView.Status.CLOSED;
    }

    private Names resolveNames(List<SeasonMarketType> offered,
                               Map<SeasonMarketType, UserPrediction> picks,
                               Map<SeasonMarketType, SeasonMarketResult> results) {
        Set<Long> teamIds = new HashSet<>();
        Set<Long> playerIds = new HashSet<>();
        for (SeasonMarketType type : offered) {
            Set<Long> bucket = type.candidate() == SeasonMarketType.Candidate.TEAM ? teamIds : playerIds;
            addIfPresent(bucket, pickedId(picks.get(type)));
            SeasonMarketResult result = results.get(type);
            addIfPresent(bucket, result == null ? null : winnerId(result));
        }
        return new Names(competitionPort.teamNames(teamIds), competitionPort.playerNames(playerIds));
    }

    private static void addIfPresent(Set<Long> bucket, Long candidateApiId) {
        if (candidateApiId != null) {
            bucket.add(candidateApiId);
        }
    }

    private SeasonMarketView toView(long leagueApiId,
                                    CompetitionPort.SeasonView season,
                                    SeasonMarketType type,
                                    SeasonMarketView.Status baseStatus,
                                    UserPrediction pick,
                                    SeasonMarketResult result,
                                    Names names) {
        boolean settled = pick != null && pick.getResult() != PredictionResult.PENDING;
        return new SeasonMarketView(
                leagueApiId,
                season.year(),
                season.label(),
                type,
                type.candidate(),
                season.firstKickoff(),
                result == null ? baseStatus : SeasonMarketView.Status.RESOLVED,
                toPick(type, pickedId(pick), names),
                result == null ? null : toPick(type, winnerId(result), names),
                settled ? pick.getOutcome() : null,
                settled ? pick.getGlobalPoints() : null);
    }

    private static Long pickedId(UserPrediction pick) {
        if (pick == null) {
            return null;
        }
        return pick.getPredictedTeamApiId() != null ? pick.getPredictedTeamApiId() : pick.getPredictedPlayerApiId();
    }

    private static Long winnerId(SeasonMarketResult result) {
        return result.getWinningTeamApiId() != null ? result.getWinningTeamApiId() : result.getWinningPlayerApiId();
    }

    private static SeasonMarketView.Pick toPick(SeasonMarketType type, Long candidateApiId, Names names) {
        if (candidateApiId == null) {
            return null;
        }
        Map<Long, String> source = type.candidate() == SeasonMarketType.Candidate.TEAM
                ? names.teams()
                : names.players();
        return new SeasonMarketView.Pick(candidateApiId, source.get(candidateApiId));
    }

    private record Names(Map<Long, String> teams, Map<Long, String> players) {
    }
}
