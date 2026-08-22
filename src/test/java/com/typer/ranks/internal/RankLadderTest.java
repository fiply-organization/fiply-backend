package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RankLadderTest {

    private static final RankProperties DEFAULTS = new RankProperties(50, 10, 120, 1.6);

    private RankLadder ladder() {
        return new RankLadder(DEFAULTS);
    }

    @Test
    void theLadderHasOneFloorPerRankedTierAndTheyOnlyGoUp() {
        List<Integer> floors = ladder().floors();

        assertThat(floors).as("twenty five divisions plus master").hasSize(26);
        assertThat(floors.getFirst()).as("bronze 1 starts at nothing").isZero();
        assertThat(floors.getLast()).isEqualTo(DEFAULTS.topRating());
        assertThat(floors).isSorted();
        assertThat(floors).doesNotHaveDuplicates();
    }

    @Test
    void aPlayerWithTooFewSettledBetsHasNoRankYet() {
        RankLadder.Standing standing = ladder().standingFor(9, 40);

        assertThat(standing.tier()).isEqualTo(RankTier.UNRANKED);
        assertThat(standing.progress())
                .as("while unranked the bar counts settled bets, not points")
                .isEqualTo(9);
        assertThat(standing.target()).isEqualTo(10);
    }

    @Test
    void theFirstRankArrivesWithTheTenthSettledBet() {
        assertThat(ladder().standingFor(10, 0).tier()).isEqualTo(RankTier.BRONZE_1);
    }

    @Test
    void aPerfectRunReachesMaster() {
        assertThat(ladder().standingFor(50, 150).tier()).isEqualTo(RankTier.MASTER);
    }

    @Test
    void progressIsMeasuredInsideTheTierNotFromZero() {
        RankLadder ladder = ladder();
        int silverFloor = ladder.floors().get(RankTier.SILVER_1.ordinal() - 1);

        RankLadder.Standing standing = ladder.standingFor(50, silverFloor + 1);

        assertThat(standing.tier()).isEqualTo(RankTier.SILVER_1);
        assertThat(standing.progress()).isEqualTo(1);
        assertThat(standing.target())
                .as("the bar fills towards the next division, not towards master")
                .isEqualTo(ladder.floors().get(RankTier.SILVER_2.ordinal() - 1) - silverFloor);
    }

    @Test
    void aLosingRunPushesThePlayerBackDown() {
        RankLadder ladder = ladder();

        RankTier strong = ladder.standingFor(50, 110).tier();
        RankTier weak = ladder.standingFor(50, 20).tier();

        assertThat(weak.ordinal())
                .as("the window forgets old wins, so the ladder has to allow the way back down")
                .isLessThan(strong.ordinal());
    }

    @Test
    void aFlatterCurveStillProducesAUsableLadder() {
        RankLadder flat = new RankLadder(new RankProperties(50, 10, 60, 1.0));

        assertThat(flat.floors()).hasSize(26).isSorted().doesNotHaveDuplicates();
        assertThat(flat.standingFor(50, 60).tier()).isEqualTo(RankTier.MASTER);
    }
}
