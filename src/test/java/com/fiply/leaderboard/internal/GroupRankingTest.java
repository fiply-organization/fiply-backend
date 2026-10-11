package com.fiply.leaderboard.internal;

import com.fiply.leaderboard.internal.port.GroupMembershipPort.GroupScope;
import com.fiply.leaderboard.internal.port.PlayerTallyPort;
import com.fiply.leaderboard.internal.port.PlayerTallyPort.Tally;
import com.fiply.shared.game.CompetitionSeason;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GroupRankingTest {

    private static final UUID ME = UUID.fromString("00000000-0000-0000-0000-0000000000aa");
    private static final UUID PEER = UUID.fromString("00000000-0000-0000-0000-0000000000bb");
    private static final UUID QUIET = UUID.fromString("00000000-0000-0000-0000-0000000000cc");
    private static final UUID GROUP = UUID.fromString("00000000-0000-0000-0000-000000000fff");
    private static final UUID OTHER_GROUP = UUID.fromString("00000000-0000-0000-0000-000000000eee");
    private static final CompetitionSeason LA_LIGA = new CompetitionSeason(140, 2025);
    private static final CompetitionSeason SERIE_A = new CompetitionSeason(135, 2025);

    @Mock
    PlayerTallyPort tallyPort;

    private GroupRanking ranking() {
        return new GroupRanking(tallyPort);
    }

    private static GroupScope scope(List<CompetitionSeason> seasons, UUID... members) {
        return new GroupScope(Set.of(members), seasons, false);
    }

    @Test
    void eachGroupIsRankedOnItsOwnActiveSeasons() {
        when(tallyPort.inSeasons(anyCollection(), eq(List.of(LA_LIGA))))
                .thenReturn(Map.of(ME, new Tally(17, 30), PEER, new Tally(42, 60)));
        when(tallyPort.inSeasons(anyCollection(), eq(List.of(SERIE_A))))
                .thenReturn(Map.of(ME, new Tally(5, 10)));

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
        when(tallyPort.inSeasons(anyCollection(), anyCollection())).thenReturn(Map.of());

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
        when(tallyPort.inSeasons(anyCollection(), anyCollection())).thenReturn(Map.of(
                ME, new Tally(42, 60), PEER, new Tally(42, 50), QUIET, new Tally(50, 70)));

        assertThat(ranking().ranksOf(ME, Map.of(GROUP, scope(List.of(LA_LIGA), ME, PEER, QUIET))).get(GROUP))
                .as("one player ahead and one level with me: second, whatever our names or accuracy")
                .isEqualTo(2);
    }

    @Test
    void aGroupIAmNotInIsLeftUnanswered() {
        assertThat(ranking().ranksOf(ME, Map.of(GROUP, scope(List.of(LA_LIGA), PEER, QUIET))))
                .as("a position among people I do not play with would be a number about nobody")
                .isEmpty();
    }
}
