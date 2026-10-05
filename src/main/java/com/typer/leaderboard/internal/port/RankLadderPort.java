package com.typer.leaderboard.internal.port;

import com.typer.ranks.RankFamily;
import com.typer.ranks.RankTier;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface RankLadderPort {

    Slice slice(String sport, Set<UUID> circle, RankFamily family, UUID viewer, Integer start, int size);

    record Slice(String seasonKey, int total, int start, List<Spot> spots) {
    }

    record Spot(UUID userId, RankTier tier, int progress, int progressTarget, Double accuracy, int position,
                int placeInTier, Integer previousPosition) {
    }
}
