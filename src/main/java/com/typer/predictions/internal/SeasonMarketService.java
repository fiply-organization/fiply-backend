package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.PickCounts;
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
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SeasonMarketService {

    private static final int TOP_OPTIONS = 3;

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

        List<SeasonMarketType> offered = SeasonMarketAvailability.offeredFor(season);
        Map<SeasonMarketType, UserPrediction> picks = picksOf(userId, leagueApiId, season.year());
        Map<SeasonMarketType, SeasonMarketResult> results = resultsOf(leagueApiId, season.year());
        SeasonMarketView.Status baseStatus = statusFor(season.startsAt());
        Map<SeasonMarketType, MarketPicks> tallies = baseStatus == SeasonMarketView.Status.OPEN
                ? Map.of()
                : tallyPicks(leagueApiId, season.year());

        Refs refs = resolveRefs(offered, picks, results, tallies);
        List<SeasonMarketView> markets = new ArrayList<>(offered.size());
        for (SeasonMarketType type : offered) {
            markets.add(toView(leagueApiId, season, type, baseStatus,
                    picks.get(type), results.get(type), tallies.get(type), refs));
        }
        return new SeasonMarketView.Summary(
                leagueApiId,
                season.year(),
                season.label(),
                (int) offered.stream().filter(picks::containsKey).count(),
                offered.size(),
                season.startsAt(),
                List.copyOf(markets));
    }

    @Transactional(readOnly = true)
    public List<SeasonMarketRow> myCompetitions() {
        UUID userId = currentUserPort.currentUserId();
        Map<String, Set<SeasonMarketType>> placed = new HashMap<>();
        predictionRepository.findSeasonPicksByUser(userId).forEach(prediction -> placed
                .computeIfAbsent(key(prediction.getLeagueApiId(), prediction.getSeasonYear()),
                        competition -> EnumSet.noneOf(SeasonMarketType.class))
                .add(prediction.getMarketType()));
        return competitionPort.currentSeasons().stream()
                .map(entry -> {
                    List<SeasonMarketType> offered = SeasonMarketAvailability.offeredFor(entry.season());
                    Set<SeasonMarketType> picked = placed.getOrDefault(
                            key(entry.leagueApiId(), entry.season().year()), Set.of());
                    return new SeasonMarketRow(
                            entry.leagueApiId(),
                            entry.season().year(),
                            entry.season().label(),
                            (int) offered.stream().filter(picked::contains).count(),
                            offered.size(),
                            entry.season().startsAt());
                })
                .toList();
    }

    private static String key(Long leagueApiId, Integer seasonYear) {
        return leagueApiId + ":" + seasonYear;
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

    private Map<SeasonMarketType, MarketPicks> tallyPicks(long leagueApiId, int seasonYear) {
        Map<SeasonMarketType, List<PickCounts.SeasonCandidate>> rows = new EnumMap<>(SeasonMarketType.class);
        for (PickCounts.SeasonCandidate row : predictionRepository.countSeasonPicks(leagueApiId, seasonYear)) {
            if (row.candidateApiId() != null) {
                rows.computeIfAbsent(row.marketType(), type -> new ArrayList<>()).add(row);
            }
        }
        Map<SeasonMarketType, MarketPicks> tallies = new EnumMap<>(SeasonMarketType.class);
        rows.forEach((type, counted) -> tallies.put(type, new MarketPicks(
                counted.stream().mapToLong(PickCounts.SeasonCandidate::total).sum(),
                List.copyOf(counted))));
        return tallies;
    }

    private SeasonMarketView.Status statusFor(OffsetDateTime deadline) {
        if (deadline == null || OffsetDateTime.now(clock).isBefore(deadline)) {
            return SeasonMarketView.Status.OPEN;
        }
        return SeasonMarketView.Status.CLOSED;
    }

    private Refs resolveRefs(List<SeasonMarketType> offered,
                             Map<SeasonMarketType, UserPrediction> picks,
                             Map<SeasonMarketType, SeasonMarketResult> results,
                             Map<SeasonMarketType, MarketPicks> tallies) {
        Set<Long> teamIds = new HashSet<>();
        Set<Long> playerIds = new HashSet<>();
        for (SeasonMarketType type : offered) {
            Set<Long> bucket = type.candidate() == SeasonMarketType.Candidate.TEAM ? teamIds : playerIds;
            addIfPresent(bucket, pickedId(picks.get(type)));
            SeasonMarketResult result = results.get(type);
            addIfPresent(bucket, result == null ? null : winnerId(result));
            MarketPicks tally = tallies.get(type);
            if (tally != null) {
                tally.candidates().stream()
                        .limit(TOP_OPTIONS)
                        .forEach(option -> addIfPresent(bucket, option.candidateApiId()));
            }
        }
        return new Refs(competitionPort.teamRefs(teamIds), competitionPort.playerRefs(playerIds));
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
                                    MarketPicks tally,
                                    Refs refs) {
        boolean settled = pick != null && pick.getResult() != PredictionResult.PENDING;
        Long myPickId = pickedId(pick);
        Long winnerApiId = result == null ? null : winnerId(result);
        return new SeasonMarketView(
                leagueApiId,
                season.year(),
                season.label(),
                type,
                type.candidate(),
                season.startsAt(),
                result == null ? baseStatus : SeasonMarketView.Status.RESOLVED,
                toPick(type, myPickId, refs),
                toPick(type, winnerApiId, refs),
                settled ? pick.getOutcome() : null,
                settled ? pick.getGlobalPoints() : null,
                toDistribution(type, tally, refs, myPickId, winnerApiId));
    }

    private static SeasonMarketView.Distribution toDistribution(SeasonMarketType type,
                                                                MarketPicks tally,
                                                                Refs refs,
                                                                Long myPickId,
                                                                Long winnerApiId) {
        if (tally == null || tally.total() == 0) {
            return null;
        }
        List<SeasonMarketView.Option> options = new ArrayList<>();
        for (PickCounts.SeasonCandidate candidate : listed(tally, myPickId, winnerApiId)) {
            options.add(new SeasonMarketView.Option(
                    toPick(type, candidate.candidateApiId(), refs),
                    candidate.total(),
                    percent(candidate.total(), tally.total()),
                    Objects.equals(candidate.candidateApiId(), winnerApiId),
                    Objects.equals(candidate.candidateApiId(), myPickId)));
        }
        return new SeasonMarketView.Distribution(tally.total(), List.copyOf(options));
    }

    private static List<PickCounts.SeasonCandidate> listed(MarketPicks tally, Long myPickId, Long winnerApiId) {
        List<PickCounts.SeasonCandidate> listed =
                new ArrayList<>(tally.candidates().stream().limit(TOP_OPTIONS).toList());
        appendIfMissing(listed, tally, myPickId);
        appendIfMissing(listed, tally, winnerApiId);
        return listed;
    }

    private static void appendIfMissing(List<PickCounts.SeasonCandidate> listed, MarketPicks tally,
                                        Long candidateApiId) {
        if (candidateApiId == null || listed.stream().anyMatch(row -> matches(row, candidateApiId))) {
            return;
        }
        listed.add(tally.candidates().stream()
                .filter(row -> matches(row, candidateApiId))
                .findFirst()
                .orElseGet(() -> new PickCounts.SeasonCandidate(null, candidateApiId, 0L)));
    }

    private static boolean matches(PickCounts.SeasonCandidate row, Long candidateApiId) {
        return Objects.equals(row.candidateApiId(), candidateApiId);
    }

    private static int percent(long count, long total) {
        return (int) Math.round(count * 100.0 / total);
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

    private static SeasonMarketView.Pick toPick(SeasonMarketType type, Long candidateApiId, Refs refs) {
        if (candidateApiId == null) {
            return null;
        }
        Map<Long, CompetitionPort.CandidateRef> source = type.candidate() == SeasonMarketType.Candidate.TEAM
                ? refs.teams()
                : refs.players();
        CompetitionPort.CandidateRef ref = source.get(candidateApiId);
        return new SeasonMarketView.Pick(
                candidateApiId,
                ref == null ? null : ref.name(),
                ref == null ? null : ref.imageUrl());
    }

    private record Refs(Map<Long, CompetitionPort.CandidateRef> teams,
                        Map<Long, CompetitionPort.CandidateRef> players) {
    }

    private record MarketPicks(long total, List<PickCounts.SeasonCandidate> candidates) {
    }
}
