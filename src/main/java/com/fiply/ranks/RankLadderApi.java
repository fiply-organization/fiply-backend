package com.fiply.ranks;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface RankLadderApi {

    LadderPage ladder(String sport, Set<UUID> circle, Set<UUID> hidden, RankFamily family, UUID viewer, Integer start,
                      int size);

    record LadderPage(String seasonKey, int total, int start, List<LadderEntry> entries) {
    }

    record LadderEntry(UUID userId, RankTier tier, int progress, int progressTarget, Integer eliteScore,
                       Double accuracy, int position, int placeInTier) {
    }
}
