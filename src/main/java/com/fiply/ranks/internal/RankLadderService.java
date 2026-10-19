package com.fiply.ranks.internal;

import com.fiply.ranks.RankFamily;
import com.fiply.ranks.RankLadderApi;
import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.domain.PlayerRankSeasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class RankLadderService implements RankLadderApi {

    private static final int BAR_TARGET = 100;
    private static final int UNRANKED_INDEX = -1;

    private final PlayerRankSeasonRepository playerSeasons;
    private final RankCalendar calendar;
    private final RankEngine engine;
    private final PreviousPositions previousPositions;

    @Override
    @Transactional(readOnly = true)
    public LadderPage ladder(String sport, Set<UUID> circle, RankFamily family, UUID viewer, Integer start,
                             int size) {
        String stored = RankSport.require(sport);
        playerSeasons.planWithActualValues();
        LocalDate today = calendar.today();
        String seasonKey = calendar.latestStarted(today).key();
        List<UUID> players = circle == null ? null : List.copyOf(circle);
        Bounds bounds = Bounds.of(family);

        Map<Integer, Integer> tierSizes = new HashMap<>();
        for (PlayerRankSeasonRepository.TierSize tier : playerSeasons.tierSizes(stored, seasonKey, players,
                bounds.min(), bounds.max())) {
            tierSizes.put(tier.getTierIndex(), tier.getPlayers().intValue());
        }
        int ranked = tierSizes.values().stream().mapToInt(Integer::intValue).sum();
        int unranked = tierSizes.getOrDefault(UNRANKED_INDEX, 0);
        Optional<Long> viewerPosition = playerSeasons.positionOf(stored, seasonKey, players,
                bounds.min(), bounds.max(), viewer);
        boolean viewerMissing = viewerPosition.isEmpty() && (family == null || family == RankFamily.UNRANKED)
                && playerSeasons.findByUserIdAndSportAndSeasonKey(viewer, stored, seasonKey).isEmpty();
        int total = ranked + (viewerMissing ? 1 : 0);
        int viewerAt = viewerPosition.map(Long::intValue).orElse(viewerMissing ? total : 1);
        int from = start != null ? Math.max(0, start) : aroundViewer(viewerAt, total, size);

        List<LadderEntry> entries = new ArrayList<>();
        int position = from;
        for (PlayerRankSeasonRepository.LadderRow row : playerSeasons.ladder(stored, seasonKey, players, bounds.min(),
                bounds.max(), from, size)) {
            position++;
            entries.add(entry(row, position, position - ahead(tierSizes, row.getTierIndex())));
        }
        if (viewerMissing && from < total && from + size >= total) {
            entries.add(new LadderEntry(viewer, RankTier.UNRANKED, 0, engine.minPredictions(), null, total,
                    unranked + 1, null));
        }
        return new LadderPage(seasonKey, total, from, withPreviousPositions(entries, stored, seasonKey, today,
                players, bounds));
    }

    private List<LadderEntry> withPreviousPositions(List<LadderEntry> entries, String sport, String seasonKey,
                                                    LocalDate today, List<UUID> players,
                                                    Bounds bounds) {
        if (entries.isEmpty()) {
            return List.of();
        }
        List<UUID> pageUsers = entries.stream().map(LadderEntry::userId).toList();
        Map<UUID, Integer> previous = players == null
                ? previousPositions.ofEveryone(sport, seasonKey, today, bounds.min(), bounds.max(), pageUsers)
                : previousInCircle(sport, seasonKey, today, players, bounds, pageUsers);
        return entries.stream()
                .map(entry -> new LadderEntry(entry.userId(), entry.tier(), entry.progress(), entry.progressTarget(),
                        entry.accuracy(), entry.position(), entry.placeInTier(), previous.get(entry.userId())))
                .toList();
    }

    private Map<UUID, Integer> previousInCircle(String sport, String seasonKey, LocalDate today, List<UUID> players,
                                                Bounds bounds, List<UUID> pageUsers) {
        Map<UUID, Integer> previous = new HashMap<>();
        for (PlayerRankSeasonRepository.PreviousPosition row : playerSeasons.previousPositionsInCircle(sport,
                seasonKey, today, players, bounds.min(), bounds.max(), pageUsers)) {
            previous.put(UUID.fromString(row.getUserId()), row.getPosition().intValue());
        }
        return previous;
    }

    private static int ahead(Map<Integer, Integer> tierSizes, int tierIndex) {
        return tierSizes.entrySet().stream()
                .filter(size -> size.getKey() > tierIndex)
                .mapToInt(Map.Entry::getValue)
                .sum();
    }

    private LadderEntry entry(PlayerRankSeasonRepository.LadderRow row, int position, int placeInTier) {
        RankTier tier = RankTier.valueOf(row.getTier());
        UUID userId = UUID.fromString(row.getUserId());
        return tier.isRanked()
                ? new LadderEntry(userId, tier, (int) Math.floor(row.getBar()), BAR_TARGET, row.getAccuracy(),
                position, placeInTier, null)
                : new LadderEntry(userId, tier, row.getSettledCount(), engine.minPredictions(), row.getAccuracy(),
                position, placeInTier, null);
    }

    static int aroundViewer(int viewerPosition, int total, int size) {
        int centred = viewerPosition - 1 - size / 2;
        return Math.max(0, Math.min(centred, total - size));
    }

    record Bounds(int min, int max) {

        static Bounds of(RankFamily family) {
            if (family == null) {
                return new Bounds(UNRANKED_INDEX, Integer.MAX_VALUE);
            }
            if (family == RankFamily.UNRANKED) {
                return new Bounds(UNRANKED_INDEX, UNRANKED_INDEX);
            }
            List<Integer> indexes = java.util.Arrays.stream(RankTier.values())
                    .filter(family::contains)
                    .map(RankEngine::indexOf)
                    .toList();
            return new Bounds(java.util.Collections.min(indexes), java.util.Collections.max(indexes));
        }
    }
}
