package com.fiply.leaderboard.internal.adapter;

import com.fiply.leaderboard.internal.port.RankLadderPort;
import com.fiply.ranks.RankFamily;
import com.fiply.ranks.RankLadderApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RanksLadderAdapter implements RankLadderPort {

    private final RankLadderApi rankLadderApi;

    @Override
    public Slice slice(String sport, Set<UUID> circle, Set<UUID> hidden, RankFamily family, UUID viewer,
                       Integer start, int size) {
        RankLadderApi.LadderPage page = rankLadderApi.ladder(sport, circle, hidden, family, viewer, start, size);
        return new Slice(page.seasonKey(), page.total(), page.start(), page.entries().stream()
                .map(entry -> new Spot(entry.userId(), entry.tier(), entry.progress(), entry.progressTarget(),
                        entry.eliteScore(), entry.accuracy(), entry.position(), entry.placeInTier()))
                .toList());
    }
}
