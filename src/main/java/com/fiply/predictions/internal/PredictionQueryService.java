package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.HistoryEntry;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.game.BetType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PredictionQueryService {

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final CompetitionPort competitionPort;
    private final GroupContextPort groupContextPort;
    private final CurrentUserPort currentUserPort;
    private final PredictionLock predictionLock;
    private final Clock clock;

    @Transactional(readOnly = true)
    public MyPrediction myPrediction(long fixtureApiId) {
        FixturePort.FixtureView fixture = fixturePort.find(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        UUID userId = currentUserPort.currentUserId();

        Map<BetType, UserPrediction> byType = new EnumMap<>(BetType.class);
        repository.findByUserIdAndFixtureApiId(userId, fixtureApiId)
                .forEach(prediction -> byType.put(prediction.getBetType(), prediction));

        List<GroupContextPort.GroupRef> groups = groupContextPort.groupsForFixture(userId, fixture.leagueApiId());
        Map<Long, CompetitionPort.CandidateRef> players = competitionPort.playerRefs(byType.values().stream()
                .map(UserPrediction::getPredictedPlayerApiId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet()));
        return MyPrediction.from(fixtureApiId, predictionLock.isLocked(fixture), byType, players,
                summarize(List.copyOf(byType.values())), groups);
    }

    @Transactional(readOnly = true)
    public List<CompetitionFixture> competitionFixtures(long competitionApiId, LocalDate date, FixtureFilter filter,
                                                        UUID groupId, ZoneId zone) {
        UUID userId = currentUserPort.currentUserId();
        if (groupId != null && !trackedLeaguesOf(userId, groupId).contains(competitionApiId)) {
            return List.of();
        }
        List<FixturePort.FixtureListItem> fixtures = fixturePort.listFixtures(competitionApiId, date, zone);
        if (fixtures.isEmpty()) {
            return List.of();
        }
        List<Long> fixtureIds = fixtures.stream().map(FixturePort.FixtureListItem::apiId).toList();
        Map<Long, List<UserPrediction>> predictionsByFixture = repository.findByUserIdAndFixtureApiIdIn(userId, fixtureIds).stream()
                .collect(Collectors.groupingBy(UserPrediction::getFixtureApiId));

        FixtureFilter effective = filter == null ? FixtureFilter.ALL : filter;
        OffsetDateTime now = OffsetDateTime.now(clock);

        record Scored(FixturePort.FixtureListItem item, CompetitionFixture.Summary summary) {
        }
        return fixtures.stream()
                .map(item -> new Scored(item, summarize(predictionsByFixture.get(item.apiId()))))
                .filter(scored -> matches(effective, scored.item(), scored.summary(), now))
                .map(scored -> toCard(competitionApiId, scored.item(), scored.summary(), null, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public PredictionHistory history(Long leagueApiId, Integer seasonYear, Boolean started, Integer limit,
                                     String cursor) {
        UUID userId = currentUserPort.currentUserId();
        int pageSize = Pagination.pageSize(limit);
        HistoryCursor position = HistoryCursor.parse(cursor);
        Limit page = Limit.of(pageSize + 1);
        boolean anyLeague = leagueApiId == null;
        long league = anyLeague ? 0L : leagueApiId;
        boolean anySeason = seasonYear == null;
        int season = anySeason ? 0 : seasonYear;
        boolean anyStart = !Boolean.TRUE.equals(started);
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<HistoryEntry> entries = position.kickoffAt() == null
                ? repository.findHistoryPage(userId, anyLeague, league, anySeason, season, anyStart, now, page)
                : repository.findHistoryPageBefore(userId, anyLeague, league, anySeason, season, anyStart, now,
                        position.kickoffAt(), position.fixtureApiId(), page);
        return historyPage(userId, null, entries,
                repository.countHistoryMatches(userId, anyLeague, league, anySeason, season, anyStart, now),
                pageSize);
    }

    @Transactional(readOnly = true)
    public PredictionHistory settledHistoryOf(UUID playerId, Long leagueApiId, Integer seasonYear, Integer limit,
                                              String cursor) {
        UUID viewerId = currentUserPort.currentUserId();
        requireVisible(viewerId, playerId);
        int pageSize = Pagination.pageSize(limit);
        HistoryCursor position = HistoryCursor.parse(cursor);
        Limit page = Limit.of(pageSize + 1);
        boolean anyLeague = leagueApiId == null;
        long league = anyLeague ? 0L : leagueApiId;
        boolean anySeason = seasonYear == null;
        int season = anySeason ? 0 : seasonYear;
        List<HistoryEntry> entries = position.kickoffAt() == null
                ? repository.findSettledHistoryPage(playerId, anyLeague, league, anySeason, season, page)
                : repository.findSettledHistoryPageBefore(playerId, anyLeague, league, anySeason, season,
                        position.kickoffAt(), position.fixtureApiId(), page);
        return historyPage(playerId, viewerId.equals(playerId) ? null : viewerId, entries,
                repository.countSettledHistoryMatches(playerId, anyLeague, league, anySeason, season), pageSize);
    }

    @Transactional(readOnly = true)
    public PredictionHistory comparedFixtures(UUID playerId, long leagueApiId, int seasonYear, Integer limit,
                                              String cursor) {
        UUID viewerId = currentUserPort.currentUserId();
        requireVisible(viewerId, playerId);
        int pageSize = Pagination.pageSize(limit);
        HistoryCursor position = HistoryCursor.parse(cursor);
        List<FixturePort.FixtureListItem> items = fixturePort.listFinishedFixtures(leagueApiId, seasonYear,
                position.kickoffAt(), position.fixtureApiId(), pageSize + 1);
        long total = fixturePort.countFinishedFixtures(leagueApiId, seasonYear);
        if (items.isEmpty()) {
            return new PredictionHistory(List.of(), total, null);
        }

        boolean more = items.size() > pageSize;
        List<FixturePort.FixtureListItem> page = more ? items.subList(0, pageSize) : items;
        List<Long> fixtureIds = page.stream().map(FixturePort.FixtureListItem::apiId).toList();
        Map<Long, List<UserPrediction>> theirs = repository.findByUserIdAndFixtureApiIdIn(playerId, fixtureIds)
                .stream()
                .collect(Collectors.groupingBy(UserPrediction::getFixtureApiId));
        Map<Long, List<UserPrediction>> mine = repository.findByUserIdAndFixtureApiIdIn(viewerId, fixtureIds)
                .stream()
                .collect(Collectors.groupingBy(UserPrediction::getFixtureApiId));
        Set<Long> pickedPlayers = new HashSet<>(pickedPlayerIds(flatten(theirs)));
        pickedPlayers.addAll(pickedPlayerIds(flatten(mine)));
        Map<Long, String> playerNames = fixturePort.playerNames(fixtureIds, pickedPlayers);

        List<CompetitionFixture> cards = page.stream()
                .map(item -> toCard(item.leagueApiId(), item, summarize(theirs.get(item.apiId())),
                        betResults(theirs.get(item.apiId()), playerNames),
                        betResults(mine.get(item.apiId()), playerNames)))
                .toList();
        FixturePort.FixtureListItem last = page.getLast();
        return new PredictionHistory(cards, total,
                more ? HistoryCursor.of(new HistoryEntry(last.apiId(), last.kickoffAt())) : null);
    }

    private void requireVisible(UUID viewerId, UUID playerId) {
        if (!viewerId.equals(playerId) && !groupContextPort.groupPeers(viewerId).contains(playerId)) {
            throw new UserNotVisibleException(playerId);
        }
    }

    private PredictionHistory historyPage(UUID userId, UUID viewerId, List<HistoryEntry> entries, long total,
                                          int pageSize) {
        if (entries.isEmpty()) {
            return new PredictionHistory(List.of(), total, null);
        }

        boolean more = entries.size() > pageSize;
        List<HistoryEntry> rows = more ? entries.subList(0, pageSize) : entries;
        List<Long> fixtureIds = rows.stream().map(HistoryEntry::fixtureApiId).distinct().toList();
        Map<Long, FixturePort.FixtureListItem> itemsByFixture = fixturePort.listFixtures(fixtureIds).stream()
                .collect(Collectors.toMap(FixturePort.FixtureListItem::apiId, item -> item));
        Map<Long, List<UserPrediction>> predictionsByFixture = repository
                .findByUserIdAndFixtureApiIdIn(userId, fixtureIds)
                .stream()
                .collect(Collectors.groupingBy(UserPrediction::getFixtureApiId));
        Map<Long, List<UserPrediction>> viewerPredictionsByFixture = viewerId == null
                ? Map.of()
                : repository.findByUserIdAndFixtureApiIdIn(viewerId, fixtureIds).stream()
                        .collect(Collectors.groupingBy(UserPrediction::getFixtureApiId));
        Set<Long> pickedPlayers = new HashSet<>(pickedPlayerIds(flatten(predictionsByFixture)));
        pickedPlayers.addAll(pickedPlayerIds(flatten(viewerPredictionsByFixture)));
        Map<Long, String> playerNames = fixturePort.playerNames(fixtureIds, pickedPlayers);

        List<CompetitionFixture> cards = fixtureIds.stream()
                .map(itemsByFixture::get)
                .filter(Objects::nonNull)
                .map(item -> toCard(item.leagueApiId(), item, summarize(predictionsByFixture.get(item.apiId())),
                        betResults(predictionsByFixture.get(item.apiId()), playerNames),
                        viewerId == null ? null
                                : betResults(viewerPredictionsByFixture.get(item.apiId()), playerNames)))
                .toList();
        return new PredictionHistory(cards, total, more ? HistoryCursor.of(rows.getLast()) : null);
    }

    @Transactional(readOnly = true)
    public List<CompetitionDayCount> competitionCounts(LocalDate date, FixtureFilter filter, UUID groupId,
                                                       ZoneId zone) {
        UUID userId = currentUserPort.currentUserId();
        List<FixturePort.FixtureListItem> fixtures =
                restrictedToGroup(fixturePort.listFixtures(date, zone), userId, groupId);
        if (fixtures.isEmpty()) {
            return List.of();
        }
        List<Long> fixtureIds = fixtures.stream().map(FixturePort.FixtureListItem::apiId).toList();
        Map<Long, List<UserPrediction>> predictionsByFixture = repository.findByUserIdAndFixtureApiIdIn(userId, fixtureIds).stream()
                .collect(Collectors.groupingBy(UserPrediction::getFixtureApiId));

        FixtureFilter effective = filter == null ? FixtureFilter.ALL : filter;
        OffsetDateTime now = OffsetDateTime.now(clock);
        Map<Long, Long> counts = fixtures.stream()
                .filter(item -> matches(effective, item, summarize(predictionsByFixture.get(item.apiId())), now))
                .collect(Collectors.groupingBy(FixturePort.FixtureListItem::leagueApiId, Collectors.counting()));
        return counts.entrySet().stream()
                .map(entry -> new CompetitionDayCount(entry.getKey(), entry.getValue().intValue()))
                .sorted(Comparator.comparingLong(CompetitionDayCount::leagueApiId))
                .toList();
    }

    @Transactional(readOnly = true)
    public FixtureDays fixtureDays(YearMonth month, FixtureFilter filter, UUID groupId, ZoneId zone) {
        UUID userId = currentUserPort.currentUserId();
        List<FixturePort.FixtureListItem> fixtures =
                restrictedToGroup(fixturePort.listFixtures(month, zone), userId, groupId);
        if (fixtures.isEmpty()) {
            return new FixtureDays(month.toString(), List.of(), List.of());
        }
        List<Long> fixtureIds = fixtures.stream().map(FixturePort.FixtureListItem::apiId).toList();
        Map<Long, List<UserPrediction>> predictionsByFixture = repository.findByUserIdAndFixtureApiIdIn(userId, fixtureIds).stream()
                .collect(Collectors.groupingBy(UserPrediction::getFixtureApiId));

        FixtureFilter effective = filter == null ? FixtureFilter.ALL : filter;
        OffsetDateTime now = OffsetDateTime.now(clock);
        Set<Long> followed = groupContextPort.leaguesTrackedByAnyGroup(userId);
        Map<LocalDate, List<FixturePort.FixtureListItem>> byDay = fixtures.stream()
                .filter(item -> matches(effective, item, summarize(predictionsByFixture.get(item.apiId())), now))
                .collect(Collectors.groupingBy(FixturePort.FixtureListItem::matchDay, TreeMap::new, Collectors.toList()));
        List<FixtureDays.DayMarker> markers = byDay.entrySet().stream()
                .map(day -> new FixtureDays.DayMarker(day.getKey(),
                        day.getValue().stream().anyMatch(item -> followed.contains(item.leagueApiId())),
                        day.getValue().stream().anyMatch(item -> !followed.contains(item.leagueApiId()))))
                .toList();
        return new FixtureDays(month.toString(), List.copyOf(byDay.keySet()), markers);
    }

    @Transactional(readOnly = true)
    public PredictionResultView predictionResult(long fixtureApiId) {
        FixturePort.FixtureOutcome outcome = fixturePort.fixtureOutcome(fixtureApiId)
                .orElseThrow(() -> new FixtureNotFoundException(fixtureApiId));
        UUID userId = currentUserPort.currentUserId();
        List<UserPrediction> predictions = repository.findByUserIdAndFixtureApiId(userId, fixtureApiId);
        boolean resolved = predictions.stream().anyMatch(prediction -> prediction.getResult() != PredictionResult.PENDING);
        if (predictions.isEmpty() || !resolved) {
            throw new PredictionResultNotReadyException(fixtureApiId);
        }
        Map<Long, String> playerNames = fixturePort.playerNames(fixtureApiId, pickedPlayerIds(predictions));
        List<PredictionResultView.BetResult> bets = predictions.stream()
                .map(prediction -> toBetResult(prediction, playerNames))
                .toList();
        int totalGlobalPoints = predictions.stream().mapToInt(UserPrediction::getGlobalPoints).sum();
        return new PredictionResultView(
                fixtureApiId,
                new PredictionResultView.ActualScore(outcome.goalsHome(), outcome.goalsAway(),
                        outcome.penaltyHome(), outcome.penaltyAway()),
                bets,
                totalGlobalPoints);
    }

    private static List<UserPrediction> flatten(Map<Long, List<UserPrediction>> byFixture) {
        return byFixture.values().stream().flatMap(List::stream).toList();
    }

    private List<PredictionResultView.BetResult> betResults(List<UserPrediction> predictions,
                                                            Map<Long, String> playerNames) {
        if (predictions == null) {
            return List.of();
        }
        return predictions.stream()
                .sorted(Comparator.comparing(UserPrediction::getBetType))
                .map(prediction -> toBetResult(prediction, playerNames))
                .toList();
    }

    private Set<Long> pickedPlayerIds(List<UserPrediction> predictions) {
        return predictions.stream()
                .map(UserPrediction::getPredictedPlayerApiId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private PredictionResultView.BetResult toBetResult(UserPrediction prediction, Map<Long, String> playerNames) {
        PredictionResultView.PlayerRef player = toPlayerRef(prediction, playerNames);
        return new PredictionResultView.BetResult(
                prediction.getBetType().name(),
                predictedLabel(prediction, player),
                player,
                prediction.getOutcome(),
                prediction.getResult(),
                prediction.getGlobalPoints());
    }

    private PredictionResultView.PlayerRef toPlayerRef(UserPrediction prediction, Map<Long, String> playerNames) {
        Long playerApiId = prediction.getPredictedPlayerApiId();
        if (playerApiId == null) {
            return null;
        }
        return new PredictionResultView.PlayerRef(playerApiId, playerNames.get(playerApiId));
    }

    private String predictedLabel(UserPrediction prediction, PredictionResultView.PlayerRef player) {
        return switch (prediction.getBetType()) {
            case EXACT_SCORE -> prediction.getPredictedHomeGoals() + ":" + prediction.getPredictedAwayGoals();
            case SCORER, ASSIST -> player.name() == null ? String.valueOf(player.id()) : player.name();
            case CARDS -> prediction.getPredictedCardsBucket().name();
        };
    }

    static CompetitionFixture.Summary summarize(List<UserPrediction> predictions) {
        if (predictions == null || predictions.isEmpty()) {
            return new CompetitionFixture.Summary(0, MatchBets.TOTAL, null, false, null, null);
        }
        UserPrediction exact = predictions.stream()
                .filter(prediction -> prediction.getBetType() == BetType.EXACT_SCORE)
                .findFirst()
                .orElse(null);
        String label = exact == null ? null : exact.getPredictedHomeGoals() + ":" + exact.getPredictedAwayGoals();
        boolean resolved = predictions.stream().anyMatch(prediction -> prediction.getResult() != PredictionResult.PENDING);
        Integer points = resolved ? predictions.stream().mapToInt(UserPrediction::getGlobalPoints).sum() : null;
        Integer hits = resolved
                ? (int) predictions.stream().filter(prediction -> prediction.getResult() == PredictionResult.WON).count()
                : null;
        return new CompetitionFixture.Summary(predictions.size(), MatchBets.TOTAL, label, resolved, points, hits);
    }

    private boolean matches(FixtureFilter filter, FixturePort.FixtureListItem item, CompetitionFixture.Summary summary, OffsetDateTime now) {
        int betsPlaced = summary.betsPlaced();
        boolean complete = betsPlaced >= summary.betsTotal();
        boolean cancelled = item.state() == FixturePort.FixtureState.CANCELLED;
        boolean over = item.state() == FixturePort.FixtureState.FINISHED || cancelled;
        return switch (filter) {
            case ALL -> true;
            case TO_PREDICT -> item.state() == FixturePort.FixtureState.UPCOMING && now.isBefore(item.kickoffAt()) && !complete;
            case LIVE -> item.state() == FixturePort.FixtureState.LIVE;
            case PLACED -> complete && !cancelled;
            case RESOLVED -> over && betsPlaced > 0;
        };
    }

    private CompetitionFixture toCard(long competitionApiId, FixturePort.FixtureListItem item,
                                      CompetitionFixture.Summary summary,
                                      List<PredictionResultView.BetResult> bets,
                                      List<PredictionResultView.BetResult> viewerBets) {
        CompetitionFixture.Score score = item.goalsHome() == null && item.goalsAway() == null
                ? null
                : new CompetitionFixture.Score(item.goalsHome(), item.goalsAway(),
                        item.penaltyHome(), item.penaltyAway());
        return new CompetitionFixture(
                item.apiId(),
                competitionApiId,
                toTeamCard(item.home()),
                toTeamCard(item.away()),
                item.kickoffAt(),
                item.kickoffAt(),
                statusLabel(item.state()),
                item.liveMinute(),
                item.liveExtraMinute(),
                item.livePeriod(),
                score,
                item.round(),
                summary,
                bets,
                viewerBets
        );
    }

    private CompetitionFixture.TeamCard toTeamCard(FixturePort.TeamRef team) {
        return new CompetitionFixture.TeamCard(team.apiId(), team.name(), team.code(), team.logo());
    }

    private String statusLabel(FixturePort.FixtureState state) {
        return switch (state) {
            case UPCOMING -> "scheduled";
            case LIVE -> "live";
            case FINISHED -> "finished";
            case ABANDONED -> "abandoned";
            case CANCELLED -> "cancelled";
            case POSTPONED -> "postponed";
        };
    }


    private List<FixturePort.FixtureListItem> restrictedToGroup(List<FixturePort.FixtureListItem> fixtures,
                                                                UUID userId, UUID groupId) {
        if (groupId == null) {
            return fixtures;
        }
        Set<Long> tracked = trackedLeaguesOf(userId, groupId);
        return fixtures.stream()
                .filter(item -> tracked.contains(item.leagueApiId()))
                .toList();
    }

    private Set<Long> trackedLeaguesOf(UUID userId, UUID groupId) {
        return groupContextPort.leaguesTrackedByGroup(userId, groupId)
                .orElseThrow(() -> new UnknownGroupException(groupId));
    }

}
