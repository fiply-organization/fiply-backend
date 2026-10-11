package com.fiply.leaderboard.internal.adapter;

import com.fiply.groups.GroupRankProvider;
import com.fiply.groups.GroupStandingScope;
import com.fiply.leaderboard.internal.GroupRanking;
import com.fiply.leaderboard.internal.port.GroupMembershipPort.GroupScope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class GroupRankAdapter implements GroupRankProvider {

    private final GroupRanking groupRanking;

    @Override
    public Map<UUID, Integer> ranksOf(UUID userId, Map<UUID, GroupStandingScope> scopes) {
        Map<UUID, GroupScope> converted = scopes.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> new GroupScope(
                        entry.getValue().members(), entry.getValue().seasons(), entry.getValue().finished())));
        return groupRanking.ranksOf(userId, converted);
    }
}
