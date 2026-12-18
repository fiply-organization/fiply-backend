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
    private static final UUID NOBODY = new UUID(0, 0);

    private final PlayerRankSeasonRepository playerSeasons;
    private final RankCalendar calendar;
    private final RankEngine engine;
    private final RankPlacement placement;

    @Override
    @Transactional(readOnly = true)
    public LadderPage ladder(String sport, Set<UUID> circle, Set<UUID> hidden, RankFamily family, UUID viewer,
                             Integer start, int size) {
        String stored = RankSport.require(sport);
        playerSeasons.planWithActualValues();
        LocalDate today = calendar.today();
        RankSeason season = calendar.latestStarted(today);
        String seasonKey = season.key();
        List<UUID> players = circle == null ? null : List.copyOf(circle);
        List<UUID> unlisted = unlisted(hidden, viewer);
        Bounds bounds = Bounds.of(family);

        Map<Integer, Integer> tierSizes = new HashMap<>();
        for (PlayerRankSeasonRepository.TierSize tier : playerSeasons.tierSizes(stored, seasonKey, players, unlisted,
                bounds.min(), bounds.max())) {
            tierSizes.put(tier.getTierIndex(), tier.getPlayers().intValue());
        }
        int ranked = tierSizes.values().stream().mapToInt(Integer::intValue).sum();
        int unranked = tierSizes.getOrDefault(UNRANKED_INDEX, 0);
        Optional<Long> viewerPosition = start != null ? Optional.empty()
                : playerSeasons.positionOf(stored, seasonKey, players, unlisted, bounds.min(), bounds.max(), viewer);
        boolean viewerMissing = viewerPosition.isEmpty() && (family == null || family == RankFamily.UNRANKED)
                && playerSeasons.findByUserIdAndSportAndSeasonKey(viewer, stored, seasonKey).isEmpty();
        int total = ranked + (viewerMissing ? 1 : 0);
        int viewerAt = viewerPosition.map(Long::intValue).orElse(viewerMissing ? total : 1);
        int from = start != null ? Math.max(0, start) : aroundViewer(viewerAt, total, size);

        List<LadderEntry> entries = new ArrayList<>();
        int position = from;
        for (PlayerRankSeasonRepository.LadderRow row : playerSeasons.ladder(stored, seasonKey, players, unlisted, bounds.min(),
                bounds.max(), from, size)) {
            position++;
            entries.add(entry(row, position, position - ahead(tierSizes, row.getTierIndex())));
        }
        if (viewerMissing && from < total && from + size >= total) {
            entries.add(new LadderEntry(viewer, RankTier.UNRANKED, 0, placement.betsToFirstRank(viewer, stored, season),
                    null, null, total, unranked + 1));
        }
        return new LadderPage(seasonKey, total, from, entries);
    }

    private static List<UUID> unlisted(Set<UUID> hidden, UUID viewer) {
        List<UUID> unlisted = hidden.stream().filter(userId -> !userId.equals(viewer)).toList();
        return unlisted.isEmpty() ? List.of(NOBODY) : unlisted;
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
        Integer eliteScore = row.getElitePoints() == null ? null : (int) Math.floor(row.getElitePoints());
        return tier.isRanked()
                ? new LadderEntry(userId, tier, (int) Math.floor(row.getBar()), BAR_TARGET, eliteScore,
                row.getAccuracy(), position, placeInTier)
                : new LadderEntry(userId, tier, row.getSettledCount(), engine.minPredictions(), null,
                row.getAccuracy(), position, placeInTier);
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
