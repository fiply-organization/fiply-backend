package com.typer.ranks.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RankLadderServiceTest {

    @Test
    void theLadderOpensWithTheCallerInTheMiddleButNeverPastEitherEnd() {
        assertThat(RankLadderService.aroundViewer(50, 200, 20)).as("rows 40..59, the caller 11th").isEqualTo(39);
        assertThat(RankLadderService.aroundViewer(3, 200, 20)).as("near the top").isZero();
        assertThat(RankLadderService.aroundViewer(199, 200, 20)).as("near the bottom, a full page").isEqualTo(180);
        assertThat(RankLadderService.aroundViewer(2, 5, 20)).as("a ladder shorter than a page").isZero();
    }
}
