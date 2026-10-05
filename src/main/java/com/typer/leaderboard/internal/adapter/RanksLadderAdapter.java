package com.typer.leaderboard.internal.adapter;

import com.typer.leaderboard.internal.port.RankLadderPort;
import com.typer.ranks.RankFamily;
import com.typer.ranks.RankLadderApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class RanksLadderAdapter implements RankLadderPort {

    private final RankLadderApi rankLadderApi;

    @Override
    public Slice slice(String sport, Set<UUID> circle, RankFamily family, UUID viewer, Integer start, int size) {
        RankLadderApi.LadderPage page = rankLadderApi.ladder(sport, circle, family, viewer, start, size);
        return new Slice(page.seasonKey(), page.total(), page.start(), page.entries().stream()
                .map(entry -> new Spot(entry.userId(), entry.tier(), entry.progress(), entry.progressTarget(),
                        entry.accuracy(), entry.position(), entry.placeInTier(), entry.previousPosition()))
                .toList());
    }
}
