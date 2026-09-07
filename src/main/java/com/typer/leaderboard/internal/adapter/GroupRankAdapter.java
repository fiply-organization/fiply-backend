package com.typer.leaderboard.internal.adapter;

import com.typer.groups.GroupRankProvider;
import com.typer.leaderboard.internal.GroupRanking;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupRankAdapter implements GroupRankProvider {

    private final GroupRanking groupRanking;

    @Override
    public Map<UUID, Integer> ranksOf(UUID userId, Map<UUID, List<UUID>> membersByGroup) {
        return groupRanking.ranksOf(userId, membersByGroup);
    }
}
