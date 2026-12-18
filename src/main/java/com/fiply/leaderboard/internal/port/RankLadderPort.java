package com.fiply.leaderboard.internal.port;

import com.fiply.ranks.RankFamily;
import com.fiply.ranks.RankTier;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface RankLadderPort {

    Slice slice(String sport, Set<UUID> circle, Set<UUID> hidden, RankFamily family, UUID viewer, Integer start,
                int size);

    record Slice(String seasonKey, int total, int start, List<Spot> spots) {
    }

    record Spot(UUID userId, RankTier tier, int progress, int progressTarget, Integer eliteScore, Double accuracy,
                int position, int placeInTier) {
    }
}
