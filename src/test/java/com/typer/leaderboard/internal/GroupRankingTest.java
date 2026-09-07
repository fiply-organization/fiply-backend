package com.typer.leaderboard.internal;

import com.typer.leaderboard.internal.port.UserDirectoryPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;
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

    @Mock
    UserDirectoryPort userDirectoryPort;

    private GroupRanking ranking() {
        return new GroupRanking(store, userDirectoryPort);
    }

    @Test
    void myRankIsAnsweredForEveryGroupAtOnce() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(ME, 17, PEER, 42));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of());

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
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of());

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, List.of(ME, PEER, QUIET))))
                .as("first place among people who all have nothing is not a position, it is a coin toss")
                .isEmpty();
    }

    @Test
    void aTieIsBrokenTheSameWayTheGroupStandingBreaksIt() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(ME, 42, PEER, 42));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of(
                ME, new UserDirectoryPort.PlayerProfile(ME, "karol", null),
                PEER, new UserDirectoryPort.PlayerProfile(PEER, "patryk", "patryk.png")));

        Map<UUID, Integer> ranks = ranking().ranksOf(ME, Map.of(GROUP, List.of(ME, PEER, QUIET)));

        assertThat(ranks.get(GROUP))
                .as("the card and the group standing must not disagree about where the same player stands")
                .isEqualTo(1);
    }

    @Test
    void onlyThePlayersLevelWithMeAreLookedUpByName() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(ME, 42, PEER, 42));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of());

        ranking().ranksOf(ME, Map.of(GROUP, List.of(ME, PEER, QUIET)));

        ArgumentCaptor<Collection<UUID>> asked = ArgumentCaptor.captor();
        verify(userDirectoryPort).profiles(asked.capture());
        assertThat(asked.getValue())
                .as("a name only decides a tie, so reading every member of every group would be waste")
                .containsExactlyInAnyOrder(ME, PEER);
    }

    @Test
    void aGroupIAmNotInIsLeftUnanswered() {
        when(store.scoresOf(anyCollection())).thenReturn(Map.of(PEER, 42));
        when(userDirectoryPort.profiles(anyCollection())).thenReturn(Map.of());

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, List.of(PEER, QUIET))))
                .as("a position among people I do not play with would be a number about nobody")
                .isEmpty();
    }
}
