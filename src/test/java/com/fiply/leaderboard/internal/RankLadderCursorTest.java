package com.fiply.leaderboard.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RankLadderCursorTest {

    @Test
    void withoutACursorTheLadderStartsAtTheTopUnlessAskedToOpenOnTheCaller() {
        assertThat(RankLadderQueryService.window(null, 20, false)).isEqualTo(new RankLadderQueryService.Window(0, 20));
        assertThat(RankLadderQueryService.window(" ", 20, true)).isEqualTo(new RankLadderQueryService.Window(null, 20));
    }

    @Test
    void aNextCursorIsTheFirstRowBelowThePage() {
        assertThat(RankLadderQueryService.window("40", 20, true))
                .as("around is ignored once there is a cursor")
                .isEqualTo(new RankLadderQueryService.Window(40, 20));
    }

    @Test
    void aPreviousCursorEndsRightAboveThePageWithoutOverlappingIt() {
        assertThat(RankLadderQueryService.window("-45", 20, false))
                .isEqualTo(new RankLadderQueryService.Window(25, 20));
        assertThat(RankLadderQueryService.window("-5", 20, false))
                .as("near the top the page is shorter instead of repeating rows")
                .isEqualTo(new RankLadderQueryService.Window(0, 5));
    }

    @Test
    void anythingElseIsNotACursorThisEndpointIssued() {
        assertThatThrownBy(() -> RankLadderQueryService.window("abc", 20, false))
                .isInstanceOf(InvalidCursorException.class);
        assertThatThrownBy(() -> RankLadderQueryService.window("-0", 20, false))
                .isInstanceOf(InvalidCursorException.class);
    }
}
