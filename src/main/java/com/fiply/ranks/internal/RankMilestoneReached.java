package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;

import java.util.UUID;

record RankMilestoneReached(long eventId, UUID userId, String seasonKey, RankEventType kind, RankTier previousTier,
                            RankTier tier) {
}
