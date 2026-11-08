package com.fiply.leaderboard.internal;

import com.fiply.leaderboard.internal.port.GroupMembershipPort.GroupScope;
import com.fiply.leaderboard.internal.port.PlayerTallyPort;
import com.fiply.shared.game.CompetitionSeason;
import com.fiply.shared.game.CountedSeason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupRankingTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID PEER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
    private static final UUID QUIET = UUID.fromString("00000000-0000-0000-0000-0000000000cc");
    private static final UUID GROUP = UUID.fromString("00000000-0000-0000-0000-000000000fff");
    private static final UUID OTHER_GROUP = UUID.fromString("00000000-0000-0000-0000-000000000eee");
    private static final OffsetDateTime SINCE = OffsetDateTime.parse("2025-08-01T00:00:00Z");
    private static final CountedSeason LA_LIGA = new CountedSeason(new CompetitionSeason(140, 2025), SINCE);
    private static final CountedSeason SERIE_A = new CountedSeason(new CompetitionSeason(135, 2025), SINCE);

    @Mock
    PlayerTallyPort tallyPort;

    private GroupRanking ranking() {
        return new GroupRanking(tallyPort);
    }

    private static GroupScope scope(List<CountedSeason> seasons, UUID... members) {
        return new GroupScope(Set.of(members), seasons, false);
    }

    @Test
    void eachGroupIsRankedOnItsOwnActiveSeasons() {
        when(tallyPort.pointsPerSeason(anyCollection(), anyCollection())).thenReturn(Map.of(
                ME, Map.of(LA_LIGA, 17L, SERIE_A, 5L),
                PEER, Map.of(LA_LIGA, 42L)));

        Map<UUID, Integer> ranks = ranking().ranksOf(ME, Map.of(
                GROUP, scope(List.of(LA_LIGA), ME, PEER, QUIET),
                OTHER_GROUP, scope(List.of(SERIE_A), ME, QUIET)));

        assertThat(ranks.get(GROUP)).isEqualTo(2);
        assertThat(ranks.get(OTHER_GROUP))
                .as("the same player can lead one group and trail in another, the seasons differ")
                .isEqualTo(1);
    }

    @Test
    void aGroupWhereNobodyHasScoredHasNoStandingToShow() {
        when(tallyPort.pointsPerSeason(anyCollection(), anyCollection())).thenReturn(Map.of());

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, scope(List.of(LA_LIGA), ME, PEER, QUIET))))
                .as("first place among people who all have nothing is not a position, it is a coin toss")
                .isEmpty();
    }

    @Test
    void aGroupWithoutAnActiveSeasonHasNoStandingEither() {
        assertThat(ranking().ranksOf(ME, Map.of(GROUP, scope(List.of(), ME, PEER)))).isEmpty();
        verifyNoInteractions(tallyPort);
    }

    @Test
    void playersLevelOnPointsShareAPlace() {
        when(tallyPort.pointsPerSeason(anyCollection(), anyCollection())).thenReturn(Map.of(
                ME, Map.of(LA_LIGA, 42L), PEER, Map.of(LA_LIGA, 42L), QUIET, Map.of(LA_LIGA, 50L)));

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, scope(List.of(LA_LIGA), ME, PEER, QUIET))).get(GROUP))
                .as("one player ahead and one level with me: second, whatever our names or accuracy")
                .isEqualTo(2);
    }

    @Test
    void allGroupsAreTalliedInOneCall() {
        when(tallyPort.pointsPerSeason(anyCollection(), anyCollection())).thenReturn(Map.of(
                ME, Map.of(LA_LIGA, 10L, SERIE_A, 10L), PEER, Map.of(LA_LIGA, 15L)));

        Map<UUID, Integer> ranks = ranking().ranksOf(ME, Map.of(
                GROUP, scope(List.of(LA_LIGA, SERIE_A), ME, PEER),
                OTHER_GROUP, scope(List.of(LA_LIGA), ME, PEER)));

        assertThat(ranks).as("Serie A counts only in the group that follows it")
                .containsEntry(GROUP, 1)
                .containsEntry(OTHER_GROUP, 2);
        verify(tallyPort, times(1)).pointsPerSeason(Set.of(ME, PEER), Set.of(LA_LIGA, SERIE_A));
    }

    @Test
    void theSameSeasonCountsFromWhenEachGroupStartedTrackingIt() {
        CountedSeason laLigaSinceNovember = new CountedSeason(LA_LIGA.season(),
                OffsetDateTime.parse("2025-11-08T00:00:00Z"));
        when(tallyPort.pointsPerSeason(anyCollection(), anyCollection())).thenReturn(Map.of(
                ME, Map.of(LA_LIGA, 74L, laLigaSinceNovember, 2L),
                PEER, Map.of(LA_LIGA, 30L, laLigaSinceNovember, 6L)));

        Map<UUID, Integer> ranks = ranking().ranksOf(ME, Map.of(
                GROUP, scope(List.of(LA_LIGA), ME, PEER),
                OTHER_GROUP, scope(List.of(laLigaSinceNovember), ME, PEER)));

        assertThat(ranks).as("points from before a group tracked the season do not carry into it")
                .containsEntry(GROUP, 1)
                .containsEntry(OTHER_GROUP, 2);
    }

    @Test
    void aGroupIAmNotInIsLeftUnanswered() {
        assertThat(ranking().ranksOf(ME, Map.of(GROUP, scope(List.of(LA_LIGA), PEER, QUIET))))
                .as("a position among people I do not play with would be a number about nobody")
                .isEmpty();
    }
}
