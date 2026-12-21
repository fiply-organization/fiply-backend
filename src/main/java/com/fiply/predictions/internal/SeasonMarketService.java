package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PickCounts;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.SeasonMarketResult;
import com.fiply.predictions.internal.domain.SeasonMarketResultRepository;
import com.fiply.predictions.internal.domain.SeasonMarketVoidRepository;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.SeasonMarketType;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SeasonMarketService {

    private static final int TOP_OPTIONS = 3;

    private final UserPredictionRepository predictionRepository;
    private final SeasonMarketResultRepository resultRepository;
    private final SeasonMarketVoidRepository voidRepository;
    private final CompetitionPort competitionPort;
    private final CurrentUserPort currentUserPort;
    private final GroupContextPort groupContextPort;
    private final Clock clock;
    private final DemoPlayers demoPlayers;
    private final SeasonMarketUnlock unlock;

    @Transactional(readOnly = true)
    public SeasonMarketView.Summary markets(long leagueApiId) {
        return marketsOf(currentUserPort.currentUserId(), leagueApiId, currentSeasonOf(leagueApiId), true, true);
    }

    @Transactional(readOnly = true)
    public SeasonMarketView.Summary memberMarkets(long leagueApiId, UUID memberId, UUID groupId, Integer seasonYear) {
        if (seasonYear == null) {
            if (!sharedGroupLeagues(memberId, groupId).contains(leagueApiId)) {
                throw new CompetitionNotFoundException(leagueApiId);
            }
            return marketsOf(memberId, leagueApiId, currentSeasonOf(leagueApiId), false, true);
        }
        if (!sharedGroupSeasons(memberId, groupId).contains(new CompetitionSeason(leagueApiId, seasonYear))) {
            throw new CompetitionNotFoundException(leagueApiId);
        }
        CompetitionPort.SeasonView season = competitionPort.season(leagueApiId, seasonYear)
                .orElseThrow(() -> new CompetitionNotFoundException(leagueApiId));
        boolean current = competitionPort.currentSeason(leagueApiId)
                .filter(candidate -> candidate.year() == seasonYear)
                .isPresent();
        return marketsOf(memberId, leagueApiId, season, false, current);
    }

    private CompetitionPort.SeasonView currentSeasonOf(long leagueApiId) {
        return competitionPort.currentSeason(leagueApiId)
                .orElseThrow(() -> new CompetitionNotFoundException(leagueApiId));
    }

    private SeasonMarketView.Summary marketsOf(UUID userId, long leagueApiId, CompetitionPort.SeasonView season,
                                               boolean own, boolean current) {

        SeasonMarketUnlock.Window window = current ? unlock.window() : null;
        SeasonMarketUnlock.Window reopened = window != null
                && !competitionPort.seasonPlayedOut(leagueApiId, season.year()) ? window : null;
        List<SeasonMarketType> offered = SeasonMarketAvailability.offeredFor(season);
        Map<SeasonMarketType, UserPrediction> picks = picksOf(userId, leagueApiId, season.year());
        Map<SeasonMarketType, List<Long>> results = resultsOf(leagueApiId, season.year());
        Set<SeasonMarketType> resolved = EnumSet.noneOf(SeasonMarketType.class);
        resolved.addAll(results.keySet());
        voidRepository.findByLeagueApiIdAndSeasonYear(leagueApiId, season.year())
                .forEach(marker -> resolved.add(marker.getMarketType()));
        boolean anyClosed = offered.stream()
                .anyMatch(type -> picksAreOver(statusOf(type, season, resolved, reopened)));
        Map<SeasonMarketType, MarketPicks> tallies = own && anyClosed
                ? tallyPicks(leagueApiId, season.year())
                : Map.of();
        Map<SeasonMarketType, UserPrediction> shown = new EnumMap<>(SeasonMarketType.class);
        picks.forEach((type, pick) -> {
            if (own || picksAreOver(statusOf(type, season, resolved, reopened))) {
                shown.put(type, pick);
            }
        });

        Refs refs = resolveRefs(leagueApiId, offered, shown, results, tallies, current);
        List<SeasonMarketView> markets = new ArrayList<>(offered.size());
        for (SeasonMarketType type : offered) {
            SeasonMarketView.Status status = statusOf(type, season, resolved, reopened);
            markets.add(toView(leagueApiId, season, type, deadlineOf(type, season, reopened), status, shown.get(type),
                    results.getOrDefault(type, List.of()),
                    picksAreOver(status) ? tallies.get(type) : null, refs));
        }
        List<SeasonMarketType> countable = countable(offered, season, resolved);
        return new SeasonMarketView.Summary(
                leagueApiId,
                season.year(),
                season.label(),
                (int) countable.stream().filter(picks::containsKey).count(),
                countable.size(),
                nearestOpenDeadline(offered, season, resolved, reopened),
                List.copyOf(markets));
    }

    @Transactional(readOnly = true)
    public List<SeasonMarketRow> myCompetitions() {
        List<CompetitionPort.CompetitionSeasonView> current = competitionPort.currentSeasons();
        return competitionsOf(currentUserPort.currentUserId(), current, reopenedAmong(() -> current));
    }

    @Transactional(readOnly = true)
    public List<SeasonMarketRow> competitionsOf(UUID userId) {
        List<CompetitionPort.CompetitionSeasonView> current = competitionPort.currentSeasons();
        return competitionsOf(userId, current, reopenedAmong(() -> current));
    }

    @Transactional(readOnly = true)
    public SeasonMarketView.Summary marketsOf(UUID userId, long leagueApiId) {
        return marketsOf(userId, leagueApiId, currentSeasonOf(leagueApiId), true, true);
    }

    private Map<String, SeasonMarketUnlock.Window> reopenedAmong(
            Supplier<List<CompetitionPort.CompetitionSeasonView>> current) {
        SeasonMarketUnlock.Window window = unlock.window();
        if (window == null) {
            return Map.of();
        }
        return current.get().stream()
                .collect(Collectors.toMap(entry -> key(entry.leagueApiId(), entry.season().year()),
                        entry -> window, (first, second) -> first));
    }

    @Transactional(readOnly = true)
    public List<SeasonMarketRow> memberCompetitions(UUID memberId, UUID groupId, Integer seasonYear) {
        if (seasonYear == null) {
            Set<Long> tracked = sharedGroupLeagues(memberId, groupId);
            List<CompetitionPort.CompetitionSeasonView> current = competitionPort.currentSeasons().stream()
                    .filter(competition -> tracked.contains(competition.leagueApiId()))
                    .toList();
            return competitionsOf(memberId, current, reopenedAmong(() -> current));
        }
        Set<CompetitionSeason> shared = sharedGroupSeasons(memberId, groupId);
        Map<String, SeasonMarketUnlock.Window> reopened = reopenedAmong(competitionPort::currentSeasons);
        return competitionsOf(memberId, shared.stream()
                .filter(tracked -> tracked.seasonYear() == seasonYear)
                .sorted(Comparator.comparingLong(CompetitionSeason::leagueApiId))
                .flatMap(tracked -> competitionPort.season(tracked.leagueApiId(), tracked.seasonYear())
                        .map(season -> new CompetitionPort.CompetitionSeasonView(tracked.leagueApiId(), season))
                        .stream())
                .toList(), reopened);
    }

    private Set<CompetitionSeason> sharedGroupSeasons(UUID memberId, UUID groupId) {
        Set<CompetitionSeason> tracked = groupContextPort.seasonsTrackedByGroup(currentUserPort.currentUserId(),
                        groupId)
                .orElseThrow(() -> new UnknownGroupException(groupId));
        if (!groupContextPort.isMember(memberId, groupId)) {
            throw new UserNotVisibleException(memberId);
        }
        return tracked;
    }

    private Set<Long> sharedGroupLeagues(UUID memberId, UUID groupId) {
        Set<Long> tracked = groupContextPort.leaguesTrackedByGroup(currentUserPort.currentUserId(), groupId)
                .orElseThrow(() -> new UnknownGroupException(groupId));
        if (!groupContextPort.isMember(memberId, groupId)) {
            throw new UserNotVisibleException(memberId);
        }
        return tracked;
    }

    private List<SeasonMarketRow> competitionsOf(UUID userId,
                                                 List<CompetitionPort.CompetitionSeasonView> competitions,
                                                 Map<String, SeasonMarketUnlock.Window> reopenedCompetitions) {
        Map<String, Map<SeasonMarketType, UserPrediction>> placed = new HashMap<>();
        predictionRepository.findSeasonPicksByUser(userId).forEach(prediction -> placed
                .computeIfAbsent(key(prediction.getLeagueApiId(), prediction.getSeasonYear()),
                        competition -> new EnumMap<>(SeasonMarketType.class))
                .put(prediction.getMarketType(), prediction));
        Map<String, Set<SeasonMarketType>> resolved = resolvedTypesOf(competitions);
        return competitions.stream()
                .map(entry -> {
                    CompetitionPort.SeasonView season = entry.season();
                    String competition = key(entry.leagueApiId(), season.year());
                    SeasonMarketUnlock.Window reopened = reopenedCompetitions.get(competition);
                    List<SeasonMarketType> offered = SeasonMarketAvailability.offeredFor(season);
                    Map<SeasonMarketType, UserPrediction> picks = placed.getOrDefault(competition, Map.of());
                    Set<SeasonMarketType> settled = resolved.getOrDefault(competition, Set.of());
                    List<SeasonMarketType> countable = countable(offered, season, settled);
                    List<UserPrediction> settledPicks = picks.values().stream()
                            .filter(pick -> pick.getResult() != PredictionResult.PENDING)
                            .toList();
                    boolean anySettled = !settledPicks.isEmpty();
                    return new SeasonMarketRow(
                            entry.leagueApiId(),
                            season.year(),
                            season.label(),
                            (int) countable.stream().filter(picks::containsKey).count(),
                            countable.size(),
                            nearestOpenDeadline(offered, season, settled, reopened),
                            nextDeadlineUnknown(offered, season, settled, reopened),
                            settled.containsAll(offered),
                            anySettled ? (int) settledPicks.stream()
                                    .filter(pick -> pick.getResult() == PredictionResult.WON).count() : null,
                            anySettled ? settledPicks.stream().mapToInt(UserPrediction::getGlobalPoints).sum() : null);
                })
                .toList();
    }

    private Map<String, Set<SeasonMarketType>> resolvedTypesOf(
            List<CompetitionPort.CompetitionSeasonView> competitions) {
        Set<Long> leagueApiIds = competitions.stream()
                .map(CompetitionPort.CompetitionSeasonView::leagueApiId)
                .collect(Collectors.toSet());
        if (leagueApiIds.isEmpty()) {
            return Map.of();
        }
        Map<String, Set<SeasonMarketType>> resolved = new HashMap<>();
        resultRepository.findByLeagueApiIdIn(leagueApiIds).forEach(result -> resolved
                .computeIfAbsent(key(result.getLeagueApiId(), result.getSeasonYear()),
                        competition -> EnumSet.noneOf(SeasonMarketType.class))
                .add(result.getMarketType()));
        voidRepository.findByLeagueApiIdIn(leagueApiIds).forEach(marker -> resolved
                .computeIfAbsent(key(marker.getLeagueApiId(), marker.getSeasonYear()),
                        competition -> EnumSet.noneOf(SeasonMarketType.class))
                .add(marker.getMarketType()));
        return resolved;
    }

    private List<SeasonMarketType> countable(List<SeasonMarketType> offered, CompetitionPort.SeasonView season,
                                             Set<SeasonMarketType> resolved) {
        return offered.stream()
                .filter(type -> SeasonMarketAvailability.countsTowardsTotal(type, season, resolved))
                .toList();
    }

    private boolean nextDeadlineUnknown(List<SeasonMarketType> offered, CompetitionPort.SeasonView season,
                                        Set<SeasonMarketType> resolved, SeasonMarketUnlock.@Nullable Window reopened) {
        return offered.stream()
                .anyMatch(type -> statusOf(type, season, resolved, reopened) == SeasonMarketView.Status.OPEN
                        && deadlineOf(type, season, reopened) == null);
    }

    private static boolean picksAreOver(SeasonMarketView.Status status) {
        return status == SeasonMarketView.Status.CLOSED || status == SeasonMarketView.Status.RESOLVED;
    }

    private OffsetDateTime nearestOpenDeadline(List<SeasonMarketType> offered, CompetitionPort.SeasonView season,
                                               Set<SeasonMarketType> resolved, SeasonMarketUnlock.@Nullable Window reopened) {
        return offered.stream()
                .filter(type -> statusOf(type, season, resolved, reopened) == SeasonMarketView.Status.OPEN)
                .map(type -> deadlineOf(type, season, reopened))
                .filter(Objects::nonNull)
                .min(OffsetDateTime::compareTo)
                .orElse(null);
    }

    private SeasonMarketView.Status statusOf(SeasonMarketType type, CompetitionPort.SeasonView season,
                                             Set<SeasonMarketType> resolved, SeasonMarketUnlock.@Nullable Window reopened) {
        if (resolved.contains(type)) {
            return SeasonMarketView.Status.RESOLVED;
        }
        if (SeasonMarketAvailability.opensLater(type, season)) {
            return SeasonMarketView.Status.UPCOMING;
        }
        return statusFor(deadlineOf(type, season, reopened));
    }

    private OffsetDateTime deadlineOf(SeasonMarketType type, CompetitionPort.SeasonView season,
                                      SeasonMarketUnlock.@Nullable Window reopened) {
        OffsetDateTime deadline = SeasonMarketAvailability.deadlineFor(type, season);
        if (reopened != null && deadline != null && !OffsetDateTime.now(clock).isBefore(deadline)) {
            return reopened.closesAt();
        }
        return deadline;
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

    private Map<SeasonMarketType, List<Long>> resultsOf(long leagueApiId, int seasonYear) {
        Map<SeasonMarketType, List<Long>> results = new EnumMap<>(SeasonMarketType.class);
        resultRepository.findByLeagueApiIdAndSeasonYear(leagueApiId, seasonYear).stream()
                .sorted(Comparator.comparing(SeasonMarketResult::getId))
                .forEach(result -> results.computeIfAbsent(result.getMarketType(), type -> new ArrayList<>())
                        .add(result.winnerApiId()));
        return results;
    }

    private Map<SeasonMarketType, MarketPicks> tallyPicks(long leagueApiId, int seasonYear) {
        Map<SeasonMarketType, List<PickCounts.SeasonCandidate>> rows = new EnumMap<>(SeasonMarketType.class);
        for (PickCounts.SeasonCandidate row : predictionRepository.countSeasonPicks(leagueApiId, seasonYear,
                demoPlayers.leftOutOfCounts())) {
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

    private Refs resolveRefs(long leagueApiId,
                             List<SeasonMarketType> offered,
                             Map<SeasonMarketType, UserPrediction> picks,
                             Map<SeasonMarketType, List<Long>> results,
                             Map<SeasonMarketType, MarketPicks> tallies,
                             boolean current) {
        Set<Long> teamIds = new HashSet<>();
        Set<Long> playerIds = new HashSet<>();
        for (SeasonMarketType type : offered) {
            Set<Long> bucket = type.candidate() == SeasonMarketType.Candidate.TEAM ? teamIds : playerIds;
            addIfPresent(bucket, pickedId(picks.get(type)));
            bucket.addAll(results.getOrDefault(type, List.of()));
            MarketPicks tally = tallies.get(type);
            if (tally != null) {
                tally.candidates().stream()
                        .limit(TOP_OPTIONS)
                        .forEach(option -> addIfPresent(bucket, option.candidateApiId()));
            }
        }
        Set<Long> myPlayers = !current ? Set.of() : offered.stream()
                .filter(type -> type.candidate() == SeasonMarketType.Candidate.PLAYER)
                .map(type -> pickedId(picks.get(type)))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return new Refs(competitionPort.teamRefs(teamIds), competitionPort.playerRefs(leagueApiId, playerIds),
                competitionPort.playerPastSeason(leagueApiId, myPlayers));
    }

    private static void addIfPresent(Set<Long> bucket, Long candidateApiId) {
        if (candidateApiId != null) {
            bucket.add(candidateApiId);
        }
    }

    private SeasonMarketView toView(long leagueApiId,
                                    CompetitionPort.SeasonView season,
                                    SeasonMarketType type,
                                    OffsetDateTime deadline,
                                    SeasonMarketView.Status status,
                                    UserPrediction pick,
                                    List<Long> winnerApiIds,
                                    MarketPicks tally,
                                    Refs refs) {
        boolean settled = pick != null && pick.getResult() != PredictionResult.PENDING;
        Long myPickId = pickedId(pick);
        return new SeasonMarketView(
                leagueApiId,
                season.year(),
                season.label(),
                type,
                type.candidate(),
                deadline,
                status,
                toMyPick(type, myPickId, refs),
                winnerApiIds.stream().map(winnerApiId -> toPick(type, winnerApiId, refs)).toList(),
                settled ? pick.getOutcome() : null,
                groupContextPort.seasonMarketPoints(type, season.decidedByFinal()),
                settled ? pick.getGlobalPoints() : null,
                toDistribution(type, tally, refs, myPickId, winnerApiIds));
    }

    private static SeasonMarketView.Distribution toDistribution(SeasonMarketType type,
                                                                MarketPicks tally,
                                                                Refs refs,
                                                                Long myPickId,
                                                                List<Long> winnerApiIds) {
        if (tally == null || tally.total() == 0) {
            return null;
        }
        List<SeasonMarketView.Option> options = new ArrayList<>();
        for (PickCounts.SeasonCandidate candidate : listed(tally, myPickId, winnerApiIds)) {
            options.add(new SeasonMarketView.Option(
                    toPick(type, candidate.candidateApiId(), refs),
                    candidate.total(),
                    percent(candidate.total(), tally.total()),
                    winnerApiIds.contains(candidate.candidateApiId()),
                    Objects.equals(candidate.candidateApiId(), myPickId)));
        }
        return new SeasonMarketView.Distribution(tally.total(), List.copyOf(options));
    }

    private static List<PickCounts.SeasonCandidate> listed(MarketPicks tally, Long myPickId,
                                                           List<Long> winnerApiIds) {
        List<PickCounts.SeasonCandidate> listed =
                new ArrayList<>(tally.candidates().stream().limit(TOP_OPTIONS).toList());
        appendIfMissing(listed, tally, myPickId);
        winnerApiIds.forEach(winnerApiId -> appendIfMissing(listed, tally, winnerApiId));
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
                ref == null ? null : ref.imageUrl(),
                null,
                null,
                ref == null ? null : ref.shirtNumber(),
                ref == null ? null : ref.kit());
    }

    private static SeasonMarketView.Pick toMyPick(SeasonMarketType type, Long candidateApiId, Refs refs) {
        SeasonMarketView.Pick pick = toPick(type, candidateApiId, refs);
        if (pick == null || type.candidate() != SeasonMarketType.Candidate.PLAYER) {
            return pick;
        }
        CompetitionPort.PlayerPastSeason past = refs.pastSeason();
        CompetitionPort.PastFigures figures = past.figures().get(candidateApiId);
        return new SeasonMarketView.Pick(pick.id(), pick.name(), pick.imageUrl(), past.label(),
                figures == null ? null : new SeasonMarketView.PastFigures(
                        figures.goals(), figures.assists(), figures.cleanSheets()),
                pick.shirtNumber(), pick.kit());
    }

    private record Refs(Map<Long, CompetitionPort.CandidateRef> teams,
                        Map<Long, CompetitionPort.CandidateRef> players,
                        CompetitionPort.PlayerPastSeason pastSeason) {
    }

    private record MarketPicks(long total, List<PickCounts.SeasonCandidate> candidates) {
    }
}
