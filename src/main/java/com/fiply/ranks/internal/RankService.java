package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.domain.PlayerRankSeason;
import com.fiply.ranks.internal.domain.PlayerRankSeasonRepository;
import com.fiply.ranks.internal.domain.RankChange;
import com.fiply.ranks.internal.domain.RankChangeRepository;
import com.fiply.ranks.internal.domain.RankDay;
import com.fiply.ranks.internal.domain.RankDayRepository;
import com.fiply.ranks.internal.domain.RankEliteCutRepository;
import com.fiply.ranks.internal.domain.RankEventRepository;
import com.fiply.ranks.internal.domain.RankSeasonRecord;
import com.fiply.ranks.internal.domain.RankSeasonRecordRepository;
import com.fiply.ranks.internal.port.CurrentUserPort;
import com.fiply.ranks.internal.port.PlayerFormPort;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RankService {

    private static final int HISTORY_LIMIT = 50;
    private static final List<UUID> NOBODY_HIDDEN = List.of(new UUID(0, 0));
    static final int UNRANKED_INDEX = -1;

    private final PlayerRankSeasonRepository playerSeasons;
    private final RankChangeRepository changeRepository;
    private final RankDayRepository dayRepository;
    private final RankSeasonRecordRepository seasonRecords;
    private final RankEventRepository eventRepository;
    private final RankEliteCutRepository eliteCuts;
    private final RankMilestones milestones;
    private final RankEventService eventService;
    private final PlayerFormPort playerFormPort;
    private final CurrentUserPort currentUserPort;
    private final RankCalendar calendar;
    private final RankEngine engine;
    private final RankPlacement placement;
    private final RankProperties properties;
    private final Clock clock;

    @Transactional
    public void recalculate(UUID userId) {
        playerSeasons.lockPlayer(userId);
        if (!playerFormPort.isActive(userId)) {
            deleteAllOf(userId);
            return;
        }
        String sport = RankSport.STORED_FOOTBALL;
        LocalDate today = calendar.today();
        Map<String, Integer> justReplayed = new HashMap<>();
        List<RankSeason> open = calendar.openSeasons(today, seasonRecords.findFrozenKeys(sport)).stream()
                .sorted(Comparator.comparing(RankSeason::startsOn))
                .toList();
        for (RankSeason season : open) {
            if (openRecord(sport, season).isFrozen()) {
                continue;
            }
            List<RankEngine.Bet> bets = playerFormPort.settledMatchBets(userId, calendar.startOf(season),
                            calendar.endOf(season)).stream()
                    .map(bet -> new RankEngine.Bet(bet.id(), bet.betType(), bet.points(), bet.maxPoints(),
                            bet.won(), bet.settledAt()))
                    .toList();
            Integer previousDivision = season.opensTheYear()
                    ? null
                    : carriedDivision(userId, sport, calendar.previous(season).key(), justReplayed);
            List<RankEngine.EliteCut> cuts = eliteCuts.findByUserIdAndSportAndSeasonKeyOrderByDecidedAtAscIdAsc(userId,
                            sport, season.key()).stream()
                    .map(cut -> new RankEngine.EliteCut(cut.isElite(), cut.getDecidedAt()))
                    .toList();
            RankEngine.Result result = engine.replay(bets, calendar.zone(), previousDivision, cuts);
            justReplayed.put(season.key(), result.division());
            persist(userId, sport, season, previousDivision != null, result);
        }
    }

    private Integer carriedDivision(UUID userId, String sport, String previousKey, Map<String, Integer> justReplayed) {
        return justReplayed.containsKey(previousKey)
                ? justReplayed.get(previousKey)
                : storedDivision(userId, sport, previousKey);
    }

    private Integer storedDivision(UUID userId, String sport, String seasonKey) {
        return playerSeasons.findByUserIdAndSportAndSeasonKey(userId, sport, seasonKey)
                .map(PlayerRankSeason::getTierIndex)
                .filter(index -> index != UNRANKED_INDEX)
                .orElse(null);
    }

    @Transactional
    public int freezeFinishedSeasons() {
        LocalDate today = calendar.today();
        OffsetDateTime now = OffsetDateTime.now(clock);
        int frozen = 0;
        for (RankSeasonRecord record : seasonRecords.findByFrozenAtIsNull()) {
            if (calendar.graceOver(seasonOf(record), today)) {
                record.freeze(now);
                frozen++;
            }
        }
        return frozen;
    }

    @Transactional(readOnly = true)
    public RankView myRank(String sport) {
        return rankFor(currentUserPort.currentUserId(), RankSport.require(sport));
    }

    @Transactional(readOnly = true)
    public RankView rankOf(UUID playerId, String sport) {
        return ofVisible(playerId, sport, this::rankFor);
    }

    @Transactional(readOnly = true)
    public List<RankHistoryEntry> myHistory(String sport) {
        return historyFor(currentUserPort.currentUserId(), RankSport.require(sport));
    }

    @Transactional(readOnly = true)
    public List<RankHistoryEntry> historyOf(UUID playerId, String sport) {
        return ofVisible(playerId, sport, this::historyFor);
    }

    @Transactional(readOnly = true)
    public List<RankFormDay> myForm(String sport, int days) {
        return formFor(currentUserPort.currentUserId(), RankSport.require(sport), days);
    }

    @Transactional(readOnly = true)
    public List<RankFormDay> formOf(UUID playerId, String sport, int days) {
        return ofVisible(playerId, sport, (userId, stored) -> formFor(userId, stored, days));
    }

    @Transactional(readOnly = true)
    public List<RankSeasonResult> mySeasons(String sport) {
        return seasonsFor(currentUserPort.currentUserId(), RankSport.require(sport));
    }

    @Transactional(readOnly = true)
    public List<RankSeasonResult> seasonsOf(UUID playerId, String sport) {
        return ofVisible(playerId, sport, this::seasonsFor);
    }

    @Transactional(readOnly = true)
    public PersonalRecord personalRecord(UUID userId) {
        String sport = RankSport.STORED_FOOTBALL;
        return new PersonalRecord(rankFor(userId, sport), historyFor(userId, sport), seasonsFor(userId, sport),
                eventService.allOf(userId));
    }

    @Transactional
    public void forget(UUID userId) {
        playerSeasons.lockPlayer(userId);
        deleteAllOf(userId);
    }

    private void deleteAllOf(UUID userId) {
        eventRepository.deleteAllOf(userId);
        eliteCuts.deleteAllOf(userId);
        changeRepository.deleteAllOf(userId);
        dayRepository.deleteAllOf(userId);
        playerSeasons.deleteAllOf(userId);
    }

    private <T> T ofVisible(UUID playerId, String sport, BiFunction<UUID, String, T> read) {
        String stored = RankSport.require(sport);
        if (!playerFormPort.isVisibleTo(currentUserPort.currentUserId(), playerId)) {
            throw new RankNotVisibleException(playerId);
        }
        return read.apply(playerId, stored);
    }

    private RankSeasonRecord openRecord(String sport, RankSeason season) {
        seasonRecords.insertIfAbsent(sport, season.key(), season.startsOn(), season.endsExclusive());
        RankSeasonRecord record = seasonRecords.findBySportAndSeasonKey(sport, season.key()).orElseThrow();
        record.reschedule(season.startsOn(), season.endsExclusive());
        return record;
    }

    private void persist(UUID userId, String sport, RankSeason season, boolean carried, RankEngine.Result result) {
        String seasonKey = season.key();
        Optional<PlayerRankSeason> existing = playerSeasons.findByUserIdAndSportAndSeasonKey(userId, sport, seasonKey);
        if (result.settledCount() == 0) {
            eventRepository.deleteSeason(userId, sport, seasonKey);
            eliteCuts.deleteSeason(userId, sport, seasonKey);
            changeRepository.deleteSeason(userId, sport, seasonKey);
            dayRepository.deleteSeason(userId, sport, seasonKey);
            existing.ifPresent(playerSeasons::delete);
            return;
        }
        PlayerRankSeason row = existing.orElseGet(() -> PlayerRankSeason.of(userId, sport, seasonKey));
        row.apply(new PlayerRankSeason.Snapshot(result.settledCount(), result.tier(),
                        result.division() == null ? UNRANKED_INDEX : result.division(), result.bar(),
                        result.elitePoints(), result.shieldLeft(),
                        result.betsSincePlacement(), result.accuracy(), result.form(),
                        result.peak() == null ? null : RankEngine.tierOf(result.peak()), result.changedAt(),
                        result.lastSettledAt(), result.lastBetId()),
                OffsetDateTime.now(clock));
        playerSeasons.save(row);
        replaceChanges(userId, sport, seasonKey, result.changes().stream()
                .map(change -> RankChange.record(userId, sport, seasonKey,
                        change.from() == null ? null : RankEngine.tierOf(change.from()),
                        RankEngine.tierOf(change.to()), change.barAfter(), change.betId(), change.at()))
                .toList());
        milestones.sync(userId, sport, season, carried, result.changes());
        replaceDays(userId, sport, seasonKey, result.days().stream()
                .map(day -> RankDay.of(userId, sport, seasonKey, day.day(), RankEngine.tierOf(day.division()),
                        day.division() == null ? UNRANKED_INDEX : day.division(), day.bar(), day.settledCount(),
                        day.accuracy()))
                .toList());
    }

    private void replaceChanges(UUID userId, String sport, String seasonKey, List<RankChange> wanted) {
        List<RankChange> stored =
                changeRepository.findByUserIdAndSportAndSeasonKeyOrderByChangedAtAscIdAsc(userId, sport, seasonKey);
        int kept = 0;
        while (kept < stored.size() && kept < wanted.size() && stored.get(kept).sameAs(wanted.get(kept))) {
            kept++;
        }
        if (kept < stored.size()) {
            changeRepository.deleteAllInBatch(stored.subList(kept, stored.size()));
        }
        changeRepository.saveAll(wanted.subList(kept, wanted.size()));
    }

    private void replaceDays(UUID userId, String sport, String seasonKey, List<RankDay> wanted) {
        Map<LocalDate, RankDay> stored = dayRepository.findByUserIdAndSportAndSeasonKeyOrderByDay(userId, sport,
                seasonKey).stream().collect(Collectors.toMap(RankDay::getDay, Function.identity()));
        List<RankDay> stale = new ArrayList<>();
        List<RankDay> fresh = new ArrayList<>();
        for (RankDay day : wanted) {
            RankDay current = stored.remove(day.getDay());
            if (current == null || !current.sameStateAs(day)) {
                fresh.add(day);
                if (current != null) {
                    stale.add(current);
                }
            }
        }
        stale.addAll(stored.values());
        if (!stale.isEmpty()) {
            dayRepository.deleteAllInBatch(stale);
        }
        dayRepository.saveAll(fresh);
    }

    private RankView rankFor(UUID userId, String sport) {
        LocalDate today = calendar.today();
        RankSeason season = calendar.latestStarted(today);
        boolean running = calendar.seasonOn(today).isPresent();
        Optional<PlayerRankSeason> row = playerSeasons.findByUserIdAndSportAndSeasonKey(userId, sport, season.key());
        RankSeasonView seasonView = RankSeasonView.of(season, running, calendar.zone());
        LocalDate next = calendar.nextStart(today);
        OffsetDateTime nextAt = next.atStartOfDay(calendar.zone()).toOffsetDateTime();
        if (row.isEmpty()) {
            return new RankView(RankSport.FOOTBALL, RankTier.UNRANKED, 0,
                    new RankView.Progress(0, placement.betsToFirstRank(userId, sport, season)),
                    engine.minPredictions(), 0, 0,
                    engine.windowSize(), 0, null, 0, null, null, null, null, null, null, null, 0, seasonView, next,
                    nextAt);
        }
        PlayerRankSeason rank = row.get();
        List<PlayerFormPort.SettledBet> bets = playerFormPort.settledMatchBets(userId, calendar.startOf(season),
                calendar.endOf(season));
        Standing standing = standingOf(rank);
        return new RankView(RankSport.FOOTBALL, rank.getTier(), rank.getTier().isRanked() ? displayed(rank.getBar()) : 0,
                progress(rank.getTier(), rank.getBar(), rank.getSettledCount()), engine.minPredictions(),
                rank.getSettledCount(),
                Math.min(rank.getSettledCount(), engine.windowSize()), engine.windowSize(),
                windowPoints(bets), rank.getAccuracy(),
                (int) bets.stream().filter(PlayerFormPort.SettledBet::won).count(), rank.getChangedAt(),
                rank.getPeakTier(), standing.position(), standing.eliteScore(), standing.aboveScore(),
                standing.leadOverSecond(), standing.eliteCutScore(),
                playerFormPort.longestPointsStreak(userId, calendar.startOf(season), calendar.endOf(season)),
                seasonView, next, nextAt);
    }

    private Standing standingOf(PlayerRankSeason rank) {
        if (!rank.getTier().isRanked()) {
            return new Standing(null, null, null, null, null);
        }
        String sport = rank.getSport();
        String seasonKey = rank.getSeasonKey();
        Integer position = playerSeasons.positionAmongEveryone(sport, seasonKey, NOBODY_HIDDEN, rank.getTierIndex(),
                rank.getTierIndex(), rank.getUserId()).map(Long::intValue).orElse(null);
        if (rank.getElitePoints() == null || position == null) {
            return new Standing(position, null, null, null, null);
        }
        int score = displayed(rank.getElitePoints());
        if (rank.getTier() == RankTier.MASTER) {
            Integer second = position == 1 ? eliteScoreAt(sport, seasonKey, 1) : null;
            return new Standing(position, score, position > 1 ? eliteScoreAt(sport, seasonKey, position - 2) : null,
                    second == null ? null : score - second, null);
        }
        long elite = playerSeasons.countBySportAndSeasonKeyAndTierIndex(sport, seasonKey, RankEngine.LEGEND);
        return new Standing(position, score, null, null,
                elite >= properties.eliteSize() ? eliteScoreAt(sport, seasonKey, elite - 1) : null);
    }

    private Integer eliteScoreAt(String sport, String seasonKey, long skip) {
        return playerSeasons.ladderOfEveryone(sport, seasonKey, NOBODY_HIDDEN, RankEngine.LEGEND, RankEngine.LEGEND,
                        skip, 1).stream()
                .findFirst()
                .map(row -> displayed(row.getElitePoints()))
                .orElse(null);
    }

    private int windowPoints(List<PlayerFormPort.SettledBet> bets) {
        return bets.subList(Math.max(0, bets.size() - engine.windowSize()), bets.size()).stream()
                .mapToInt(PlayerFormPort.SettledBet::points)
                .sum();
    }

    private List<RankHistoryEntry> historyFor(UUID userId, String sport) {
        return changeRepository.findByUserIdAndSportOrderByChangedAtDescIdDesc(userId, sport, Limit.of(HISTORY_LIMIT))
                .stream()
                .map(change -> new RankHistoryEntry(change.getSeasonKey(), change.getPreviousTier(), change.getTier(),
                        direction(change), displayed(change.getBar()), change.getChangedAt()))
                .toList();
    }

    private List<RankFormDay> formFor(UUID userId, String sport, int days) {
        LocalDate today = calendar.today();
        Map<String, List<RankDay>> daysBySeason = new HashMap<>();
        Map<String, Integer> firstRankTargets = new HashMap<>();
        List<RankFormDay> form = new ArrayList<>(days);
        for (LocalDate date = today.minusDays(days - 1L); !date.isAfter(today); date = date.plusDays(1)) {
            Optional<RankSeason> season = calendar.seasonOn(date);
            if (season.isEmpty()) {
                form.add(new RankFormDay(date, null, null, null));
                continue;
            }
            String seasonKey = season.get().key();
            List<RankDay> seasonDays = daysBySeason.computeIfAbsent(seasonKey,
                    key -> dayRepository.findByUserIdAndSportAndSeasonKeyOrderByDay(userId, sport, key));
            RankDay last = null;
            for (RankDay day : seasonDays) {
                if (day.getDay().isAfter(date)) {
                    break;
                }
                last = day;
            }
            if (last == null) {
                int target = firstRankTargets.computeIfAbsent(seasonKey,
                        key -> placement.betsToFirstRank(userId, sport, season.get()));
                form.add(new RankFormDay(date, seasonKey, RankTier.UNRANKED, new RankView.Progress(0, target)));
            } else {
                form.add(new RankFormDay(date, seasonKey, last.getTier(),
                        progress(last.getTier(), last.getBar(), last.getSettledCount())));
            }
        }
        return List.copyOf(form);
    }

    private List<RankSeasonResult> seasonsFor(UUID userId, String sport) {
        Map<String, PlayerRankSeason> rows = playerSeasons.findByUserIdAndSport(userId, sport).stream()
                .collect(Collectors.toMap(PlayerRankSeason::getSeasonKey, Function.identity()));
        List<RankSeasonResult> results = new ArrayList<>();
        for (RankSeasonRecord record : seasonRecords.findBySportAndFrozenAtIsNotNullOrderByStartsOnDesc(sport)) {
            PlayerRankSeason row = rows.get(record.getSeasonKey());
            if (row == null) {
                continue;
            }
            results.add(new RankSeasonResult(RankSeasonView.of(seasonOf(record), false, calendar.zone()), row.getTier(),
                    row.getPeakTier(), row.getSettledCount(), row.getAccuracy()));
        }
        return List.copyOf(results);
    }

    private RankView.Progress progress(RankTier tier, double bar, int settledCount) {
        return tier.isRanked()
                ? new RankView.Progress(displayed(bar), 100)
                : new RankView.Progress(settledCount, engine.minPredictions());
    }

    private static int displayed(double bar) {
        return (int) Math.floor(bar);
    }

    private static RankSeason seasonOf(RankSeasonRecord record) {
        String[] parts = record.getSeasonKey().split("-", 2);
        return new RankSeason(RankSeason.Kind.valueOf(parts[1]), Integer.parseInt(parts[0]), record.getStartsOn(),
                record.getEndsOn());
    }

    private static RankDirection direction(RankChange change) {
        if (change.getPreviousTier() == null || change.getPreviousTier() == RankTier.UNRANKED) {
            return RankDirection.FIRST;
        }
        return change.getTier().ordinal() > change.getPreviousTier().ordinal()
                ? RankDirection.UP
                : RankDirection.DOWN;
    }

    private record Standing(Integer position, Integer eliteScore, Integer aboveScore, Integer leadOverSecond,
                            Integer eliteCutScore) {
    }

    public record PersonalRecord(RankView current, List<RankHistoryEntry> history, List<RankSeasonResult> seasons,
                                 List<RankEventView> events) {
    }
}
