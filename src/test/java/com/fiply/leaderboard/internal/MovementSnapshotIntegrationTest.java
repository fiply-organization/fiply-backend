package com.fiply.leaderboard.internal;

import com.fiply.IntegrationTest;
import com.fiply.groups.GroupRankProvider;
import com.fiply.groups.GroupStandingScope;
import com.fiply.shared.game.CompetitionSeason;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class MovementSnapshotIntegrationTest {

    @Autowired
    MovementSnapshot snapshot;

    @Autowired
    GroupRankProvider rankProvider;

    @Test
    void theSnapshotRemembersWhenItWasTaken() {
        Instant takenAt = Instant.parse("2026-10-14T02:00:00Z");

        snapshot.take(takenAt);

        assertThat(snapshot.takenAt()).as("group movement compares with the points settled before this moment")
                .contains(takenAt);
    }

    @Test
    void aGroupCardIsRankedOnTheGroupsSeasonsOnly() {
        UUID me = UUID.randomUUID();
        UUID ahead = UUID.randomUUID();
        UUID group = UUID.randomUUID();

        assertThat(rankProvider.ranksOf(me, Map.of(group, new GroupStandingScope(Set.of(me, ahead),
                        List.of(new CompetitionSeason(999_001L, 2026)), false))))
                .as("groups publishes the interface and leaderboard fills it in; nobody has scored in the "
                        + "group's seasons, so there is no place to show")
                .isEmpty();
    }
}
