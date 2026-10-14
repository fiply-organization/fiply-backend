package com.fiply.leaderboard.internal;

import com.fiply.IntegrationTest;
import com.fiply.groups.GroupRankProvider;
import com.fiply.groups.GroupStandingScope;
import com.fiply.shared.game.CompetitionSeason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class LeaderboardStoreIntegrationTest {

    private static final Instant NOON = Instant.parse("2026-08-01T12:00:00Z");

    @Autowired
    LeaderboardStore store;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    GroupRankProvider rankProvider;

    @BeforeEach
    void clearLeaderboard() {
        redis.delete(List.of("leaderboard:global", "leaderboard:calculated-at", "leaderboard:global:previous"));
    }

    @Test
    void aSnapshotFreezesYesterdaysPositionsWhileTodaysKeepMoving() {
        UUID climber = UUID.randomUUID();
        UUID slider = UUID.randomUUID();
        store.record(climber, 10, NOON);
        store.record(slider, 20, NOON);

        store.snapshotPositions(Instant.now());
        store.record(climber, 30, NOON.plusSeconds(60));

        assertThat(store.previousPlacesOf(List.of(climber)).get(climber))
                .as("the snapshot is what the badge compares against, so it must not move with the score")
                .isEqualTo(2);
        assertThat(store.previousPlacesOf(List.of(slider)).get(slider)).isEqualTo(1);
        assertThat(store.topScores(0, 10))
                .extracting(LeaderboardStore.Entry::userId)
                .containsExactly(climber, slider);
    }

    @Test
    void levelScoresShareAPlaceTodayAndInTheSnapshot() {
        UUID first = UUID.randomUUID();
        UUID level = UUID.randomUUID();
        UUID behind = UUID.randomUUID();
        store.record(first, 20, NOON);
        store.record(level, 20, NOON);
        store.record(behind, 5, NOON);
        store.snapshotPositions(Instant.now());

        assertThat(store.placeFor(20)).isEqualTo(1);
        assertThat(store.placeFor(5)).as("two players ahead, so third, not second").isEqualTo(3);
        assertThat(store.previousPlacesOf(List.of(level)).get(level)).isEqualTo(1);
        assertThat(store.previousPlacesOf(List.of(behind)).get(behind)).isEqualTo(3);
    }

    @Test
    void aWholePageOfPreviousPlacesComesBackInOneCall() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID newcomer = UUID.randomUUID();
        store.record(first, 30, NOON);
        store.record(second, 10, NOON);
        store.snapshotPositions(Instant.now());
        store.record(newcomer, 50, NOON);

        assertThat(store.previousPlacesOf(List.of(newcomer, second, first)))
                .as("a player missing from the snapshot is left out rather than given a made-up place")
                .containsOnly(Map.entry(first, 1), Map.entry(second, 2));
    }

    @Test
    void aPlayerWhoJoinedSinceTheSnapshotHasNoPreviousPosition() {
        UUID newcomer = UUID.randomUUID();
        store.snapshotPositions(Instant.now());
        store.record(newcomer, 5, NOON);

        assertThat(store.previousPlacesOf(List.of(newcomer)).get(newcomer))
                .as("null is the honest answer and the client draws a dash, rather than inventing a jump")
                .isNull();
        assertThat(store.previousScoresOf(Set.of(newcomer))).isEmpty();
    }

    @Test
    void aDeletedAccountLeavesTheSnapshotToo() {
        UUID leaving = UUID.randomUUID();
        store.record(leaving, 9, NOON);
        store.snapshotPositions(Instant.now());

        store.forget(leaving);

        assertThat(store.previousPlacesOf(List.of(leaving)).get(leaving)).isNull();
    }

    @Test
    void recordsScoresAndReadsThemBackHighestFirst() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        store.record(first, 17, NOON);
        store.record(second, 42, NOON);

        assertThat(store.topScores(0, 10))
                .extracting(LeaderboardStore.Entry::userId)
                .containsExactly(second, first);
        assertThat(store.totalRanked()).isEqualTo(2);
    }

    @Test
    void anOlderEventNeverOverwritesAFresherTotal() {
        UUID userId = UUID.randomUUID();
        store.record(userId, 42, NOON);

        boolean applied = store.record(userId, 5, NOON.minusSeconds(60));

        assertThat(applied).isFalse();
        assertThat(store.scoresOf(Set.of(userId))).containsEntry(userId, 42);
    }

    @Test
    void replayingTheSameEventChangesNothing() {
        UUID userId = UUID.randomUUID();
        store.record(userId, 42, NOON);

        assertThat(store.record(userId, 42, NOON)).as("at-least-once delivery must be harmless").isFalse();
        assertThat(store.totalRanked()).isEqualTo(1);
        assertThat(store.scoresOf(Set.of(userId))).containsEntry(userId, 42);
    }

    @Test
    void aNewerEventReplacesTheTotal() {
        UUID userId = UUID.randomUUID();
        store.record(userId, 5, NOON);

        assertThat(store.record(userId, 42, NOON.plusSeconds(60))).isTrue();
        assertThat(store.scoresOf(Set.of(userId))).containsEntry(userId, 42);
    }

    @Test
    void playersWithoutAnyRecordedTotalCountAsZero() {
        UUID scored = UUID.randomUUID();
        UUID never = UUID.randomUUID();
        store.record(scored, 7, NOON);

        assertThat(store.scoresOf(Set.of(scored, never)))
                .containsEntry(scored, 7)
                .containsEntry(never, 0);
    }

    @Test
    void pagingWalksTheStandingInOrder() {
        UUID top = UUID.randomUUID();
        UUID middle = UUID.randomUUID();
        UUID bottom = UUID.randomUUID();
        store.record(top, 30, NOON);
        store.record(middle, 20, NOON);
        store.record(bottom, 10, NOON);

        assertThat(store.topScores(0, 2)).extracting(LeaderboardStore.Entry::userId).containsExactly(top, middle);
        assertThat(store.topScores(2, 2)).extracting(LeaderboardStore.Entry::userId).containsExactly(bottom);
    }

    @Test
    void aDeletedAccountLeavesTheStandingInsteadOfHauntingIt() {
        UUID leaving = UUID.randomUUID();
        UUID staying = UUID.randomUUID();
        store.record(leaving, 42, NOON);
        store.record(staying, 17, NOON);

        store.forget(leaving);

        assertThat(store.topScores(0, 10))
                .extracting(LeaderboardStore.Entry::userId)
                .as("a row nobody can look up would show a bare uuid with its old points")
                .containsExactly(staying);
        assertThat(store.totalRanked())
                .as("the count drives pagination, so a ghost pushes clients into an empty tail")
                .isEqualTo(1);
    }

    @Test
    void aGroupCardIsRankedOnTheGroupsSeasonsNotOnLifetimePoints() {
        UUID me = UUID.randomUUID();
        UUID ahead = UUID.randomUUID();
        UUID group = UUID.randomUUID();
        store.record(ahead, 42, NOON);
        store.record(me, 17, NOON);

        assertThat(rankProvider.ranksOf(me, Map.of(group, new GroupStandingScope(Set.of(me, ahead),
                        List.of(new CompetitionSeason(999_001L, 2026)), false))))
                .as("groups publishes the interface and leaderboard fills it in; lifetime points from the "
                        + "global standing do not count in a group whose seasons nobody has scored in")
                .isEmpty();
    }

    @Test
    void forgettingSomebodyTwiceIsHarmless() {
        UUID leaving = UUID.randomUUID();
        store.record(leaving, 42, NOON);

        store.forget(leaving);
        store.forget(leaving);

        assertThat(store.totalRanked()).isZero();
    }
}
