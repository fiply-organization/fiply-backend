package com.typer.leaderboard.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupRankingTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID PEER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
    private static final UUID QUIET = UUID.fromString("00000000-0000-0000-0000-0000000000cc");
    private static final UUID GROUP = UUID.fromString("00000000-0000-0000-0000-000000000fff");
    private static final UUID OTHER_GROUP = UUID.fromString("00000000-0000-0000-0000-000000000eee");

    @Mock
    LeaderboardStore store;

    private GroupRanking ranking() {
        return new GroupRanking(store);
    }

    @Test
    void myRankIsAnsweredForEveryGroupAtOnce() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(ME, 17, PEER, 42));

        Map<UUID, Integer> ranks = ranking().ranksOf(ME, Map.of(
                GROUP, List.of(ME, PEER, QUIET),
                OTHER_GROUP, List.of(ME, QUIET)));

        assertThat(ranks.get(GROUP))
                .as("one call answers the whole list of cards, whatever the number of groups")
                .isEqualTo(2);
        assertThat(ranks.get(OTHER_GROUP)).isEqualTo(1);
        verify(store).scoresOf(anyCollection());
    }

    @Test
    void aGroupWhereNobodyHasScoredHasNoStandingToShow() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of());

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, List.of(ME, PEER, QUIET))))
                .as("first place among people who all have nothing is not a position, it is a coin toss")
                .isEmpty();
    }

    @Test
    void playersLevelOnPointsShareAPlace() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(ME, 42, PEER, 42, QUIET, 50));

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, List.of(ME, PEER, QUIET))).get(GROUP))
                .as("one player ahead and one level with me: second, whatever our names")
                .isEqualTo(2);
    }

    @Test
    void aGroupIAmNotInIsLeftUnanswered() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(PEER, 42));

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, List.of(PEER, QUIET))))
                .as("a position among people I do not play with would be a number about nobody")
                .isEmpty();
    }
}
