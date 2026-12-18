package com.fiply.ranks.internal;

import com.fiply.ranks.RankTier;
import com.fiply.shared.game.BetType;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class RankEngineTest {

    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    private static final OffsetDateTime START = OffsetDateTime.of(2026, 8, 10, 18, 0, 0, 0, ZoneOffset.UTC);

    static RankProperties defaults() {
        return properties(-10.0);
    }

    static RankProperties properties(double targetMin) {
        return properties(targetMin, 100);
    }

    static RankProperties properties(double targetMin, int eliteSize) {
        return new RankProperties(50, 15,
                Map.of(BetType.EXACT_SCORE, 2900, BetType.SCORER, 3200, BetType.ASSIST, 1800, BetType.CARDS, 5400),
                targetMin, 0.9, 4.0, 0.5, 1.0, 100, 0.5, RankTier.GOLD_5, 50, 75, 8, eliteSize, 2,
                new RankProperties.Season("Europe/Warsaw", Duration.ofDays(4), "0 30 5 * * *", "06-13", 106L, "07-17",
                        "12-20"));
    }

    private final List<RankEngine.Bet> bets = new ArrayList<>();

    private void bet(BetType type, int points, int max) {
        bets.add(new RankEngine.Bet(UUID.randomUUID(), type, points, max, points > 0, START.plusHours(bets.size())));
    }

    private void placementBasket(int exact1, int exact2, int exact3, int exact4) {
        bet(BetType.EXACT_SCORE, exact1, 4);
        bet(BetType.EXACT_SCORE, exact2, 4);
        bet(BetType.EXACT_SCORE, exact3, 4);
        bet(BetType.EXACT_SCORE, exact4, 4);
    }

    private RankEngine.Result replay(RankProperties properties) {
        return new RankEngine(properties).replay(List.copyOf(bets), WARSAW, null, List.of());
    }

    private RankEngine.Result replay(RankProperties properties, RankEngine.EliteCut... cuts) {
        return new RankEngine(properties).replay(List.copyOf(bets), WARSAW, null, List.of(cuts));
    }

    private RankEngine.EliteCut cutAfterBet(int bet, boolean elite) {
        return new RankEngine.EliteCut(elite, bets.get(bet - 1).settledAt().plusMinutes(30));
    }

    private RankEngine.Result replayFirst(int count, Integer previousSeasonDivision) {
        return new RankEngine(defaults()).replay(List.copyOf(bets.subList(0, count)), WARSAW, previousSeasonDivision,
                List.of());
    }

    private void theAnalystsFifteenBets(int scorer1, int assist3, int cards1, int cards2) {
        placementBasket(4, 2, 0, 2);
        bet(BetType.SCORER, scorer1, 2);
        bet(BetType.SCORER, 0, 2);
        bet(BetType.SCORER, 0, 2);
        bet(BetType.SCORER, 2, 2);
        bet(BetType.ASSIST, 0, 2);
        bet(BetType.ASSIST, 0, 2);
        bet(BetType.ASSIST, assist3, 2);
        bet(BetType.ASSIST, 0, 2);
        bet(BetType.CARDS, cards1, 1);
        bet(BetType.CARDS, cards2, 1);
        bet(BetType.CARDS, 0, 1);
    }

    @Test
    void aPlayerStaysUnrankedUntilTheFifteenthSettledBet() {
        for (int i = 0; i < 14; i++) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }

        RankEngine.Result result = replay(defaults());

        assertThat(result.tier()).isEqualTo(RankTier.UNRANKED);
        assertThat(result.settledCount()).isEqualTo(14);
        assertThat(result.changes()).isEmpty();
    }

    @Test
    void placementPullsAHotStartTowardsTheMiddleAndCapsItAtGoldFive() {
        theAnalystsFifteenBets(2, 2, 1, 1);

        RankEngine.Result result = replay(defaults());

        assertThat(result.accuracy()).isEqualTo(16.0 / 35, within(1e-9));
        assertThat(result.form()).isEqualTo(16.4, within(1e-9));
        assertThat(result.tier()).as("position 20.2 is capped at Gold 5").isEqualTo(RankTier.GOLD_5);
        assertThat(result.bar()).isEqualTo(50.0);
        assertThat(result.changes()).singleElement()
                .satisfies(change -> assertThat(change.direction()).isEqualTo(RankDirection.FIRST));
    }

    @Test
    void placementOfTheSameBasketWithNinePointsIsSilverFive() {
        placementBasket(2, 2, 0, 2);
        bet(BetType.SCORER, 0, 2);
        bet(BetType.SCORER, 0, 2);
        bet(BetType.SCORER, 0, 2);
        bet(BetType.SCORER, 2, 2);
        bet(BetType.ASSIST, 0, 2);
        bet(BetType.ASSIST, 0, 2);
        bet(BetType.ASSIST, 0, 2);
        bet(BetType.ASSIST, 0, 2);
        bet(BetType.CARDS, 1, 1);
        bet(BetType.CARDS, 0, 1);
        bet(BetType.CARDS, 0, 1);

        RankEngine.Result result = replay(defaults());

        assertThat(result.form()).isEqualTo(-3.6, within(1e-9));
        assertThat(result.tier()).isEqualTo(RankTier.SILVER_5);
    }

    @Test
    void placementOfTheSameBasketWithFourPointsIsBronzeTwo() {
        placementBasket(2, 0, 0, 0);
        for (int i = 0; i < 4; i++) {
            bet(BetType.SCORER, 0, 2);
        }
        for (int i = 0; i < 4; i++) {
            bet(BetType.ASSIST, 0, 2);
        }
        bet(BetType.CARDS, 1, 1);
        bet(BetType.CARDS, 1, 1);
        bet(BetType.CARDS, 0, 1);

        assertThat(replay(defaults()).tier()).isEqualTo(RankTier.BRONZE_2);
    }

    @Test
    void aStrongRunPromotesAndTheNewDivisionStartsAtZeroBehindAShield() {
        for (int i = 0; i < 15; i++) {
            bet(BetType.CARDS, 0, 1);
        }
        for (int i = 0; i < 40; i++) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }

        RankEngine.Result result = replay(defaults());

        RankEngine.Change promotion = result.changes().stream()
                .filter(change -> change.direction() == RankDirection.UP)
                .findFirst().orElseThrow();
        assertThat(promotion.barAfter()).isZero();
        assertThat(promotion.barBefore()).isBetween(0.0, 100.0);
        assertThat(promotion.to()).isEqualTo(promotion.from() + 1);
        assertThat(result.changes()).noneMatch(change -> change.direction() == RankDirection.DOWN);
        assertThat(result.peak()).isGreaterThan(0);
    }

    @Test
    void aDemotionStartsTheLowerDivisionAtSeventyFive() {
        theAnalystsFifteenBets(2, 2, 1, 1);
        for (int i = 0; i < 60; i++) {
            bet(BetType.EXACT_SCORE, 0, 4);
        }

        RankEngine.Result result = replay(defaults());

        RankEngine.Change demotion = result.changes().stream()
                .filter(change -> change.direction() == RankDirection.DOWN)
                .findFirst().orElseThrow();
        assertThat(demotion.from()).isEqualTo(RankEngine.indexOf(RankTier.GOLD_5));
        assertThat(demotion.to()).isEqualTo(RankEngine.indexOf(RankTier.GOLD_4));
        assertThat(demotion.barAfter()).isEqualTo(75.0);
        assertThat(demotion.barBefore()).isBetween(0.0, 100.0);
    }

    @Test
    void theBottomDivisionHoldsTheBarAtZero() {
        for (int i = 0; i < 80; i++) {
            bet(BetType.EXACT_SCORE, 0, 4);
        }

        RankEngine.Result result = replay(defaults());

        assertThat(result.tier()).isEqualTo(RankTier.BRONZE_1);
        assertThat(result.bar()).isZero();
        assertThat(result.changes()).extracting(RankEngine.Change::direction).containsExactly(RankDirection.FIRST);
    }

    @Test
    void aFullDiamondFiveBarJoinsTheElitePoolWithAnUncappedScoreButNotFiplyElite() {
        for (int i = 0; i < 400; i++) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }

        RankEngine.Result result = replay(properties(-100.0));

        assertThat(result.tier()).isEqualTo(RankTier.DIAMOND_5);
        assertThat(result.bar()).isEqualTo(100.0);
        assertThat(result.elitePoints()).isGreaterThan(400.0);
        assertThat(result.changes()).noneMatch(change -> change.to() == RankEngine.LEGEND);
    }

    @Test
    void theDailyCheckMakesAPoolPlayerFiplyEliteWithoutTouchingTheScore() {
        climbIntoThePool();
        RankEngine.Result before = replay(defaults());
        RankEngine.EliteCut cut = cutAfterBet(bets.size(), true);

        RankEngine.Result result = replay(defaults(), cut);

        assertThat(result.tier()).isEqualTo(RankTier.MASTER);
        assertThat(result.peak()).isEqualTo(RankEngine.LEGEND);
        assertThat(result.elitePoints()).isEqualTo(before.elitePoints());
        assertThat(result.changedAt()).isEqualTo(cut.at());
        assertThat(result.changes().getLast()).isEqualTo(new RankEngine.Change(RankEngine.LEGEND - 1,
                RankEngine.LEGEND, RankDirection.UP, 100.0, 100.0, bets.getLast().id(), cut.at()));
    }

    @Test
    void aCheckBeforeThePlayerReachedThePoolIsIgnored() {
        climbIntoThePool();

        RankEngine.Result result = replay(defaults(), cutAfterBet(16, true));

        assertThat(result.tier()).isEqualTo(RankTier.DIAMOND_5);
        assertThat(result.changes()).noneMatch(change -> change.to() == RankEngine.LEGEND);
    }

    @Test
    void droppingOutOfTheTopKeepsTheScoreAndThePlaceInThePool() {
        climbIntoThePool();
        RankEngine.EliteCut in = cutAfterBet(bets.size(), true);
        bet(BetType.EXACT_SCORE, 4, 4);
        RankEngine.EliteCut out = cutAfterBet(bets.size(), false);
        double score = replay(defaults()).elitePoints();

        RankEngine.Result result = replay(defaults(), in, out);

        assertThat(result.tier()).isEqualTo(RankTier.DIAMOND_5);
        assertThat(result.bar()).isEqualTo(100.0);
        assertThat(result.elitePoints()).isEqualTo(score);
        assertThat(result.changes().getLast().direction()).isEqualTo(RankDirection.DOWN);
        assertThat(result.changes().getLast().at()).isEqualTo(out.at());
    }

    @Test
    void aScoreBelowZeroDropsFiplyEliteToDiamondFiveAtSeventyFiveAtOnce() {
        climbIntoThePool();
        RankEngine.EliteCut in = cutAfterBet(bets.size(), true);
        while (replay(defaults(), in).elitePoints() != null) {
            bet(BetType.EXACT_SCORE, 0, 4);
        }

        RankEngine.Result result = replay(defaults(), in);

        RankEngine.Change drop = result.changes().getLast();
        assertThat(drop.from()).isEqualTo(RankEngine.LEGEND);
        assertThat(drop.to()).isEqualTo(RankEngine.LEGEND - 1);
        assertThat(drop.barAfter()).isEqualTo(75.0);
        assertThat(drop.at()).isEqualTo(bets.getLast().settledAt());
        assertThat(result.tier()).isEqualTo(RankTier.DIAMOND_5);
        assertThat(result.bar()).isEqualTo(75.0);
    }

    @Test
    void thePromotionShieldHoldsTheEliteScoreAtZero() {
        climbIntoThePool();
        RankEngine.EliteCut in = cutAfterBet(bets.size(), true);
        bet(BetType.EXACT_SCORE, 0, 4);

        RankEngine.Result result = replay(defaults(), in);

        assertThat(result.tier()).isEqualTo(RankTier.MASTER);
        assertThat(result.elitePoints()).isGreaterThanOrEqualTo(0.0);
        assertThat(result.shieldLeft()).isEqualTo(7);
    }

    private void climbIntoThePool() {
        for (int i = 0; i < 15; i++) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }
        while (replay(defaults()).elitePoints() == null) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }
    }

    @Test
    void theSameBetsAlwaysGiveTheSameRank() {
        theAnalystsFifteenBets(2, 2, 1, 1);
        for (int i = 0; i < 30; i++) {
            bet(i % 2 == 0 ? BetType.SCORER : BetType.ASSIST, i % 3 == 0 ? 2 : 0, 2);
        }

        assertThat(replay(defaults()))
                .as("the nightly replay from scratch must land exactly where the bet-by-bet updates did")
                .isEqualTo(replay(defaults()));
    }

    @Test
    void aPlayerRankedInActOneStartsActTwoTwoDivisionsLowerFromTheFirstBetWithNoGoldCap() {
        bet(BetType.EXACT_SCORE, 0, 4);
        int master = RankEngine.indexOf(RankTier.MASTER);

        RankEngine.Result result = replayFirst(1, master);

        assertThat(result.division()).isEqualTo(master - 2);
        assertThat(result.bar()).isEqualTo(50.0);
        assertThat(result.changes()).extracting(RankEngine.Change::direction).containsExactly(RankDirection.FIRST);
    }

    @Test
    void aCarriedOverRankNeverGoesBelowTheBottomDivision() {
        bet(BetType.EXACT_SCORE, 4, 4);

        assertThat(replayFirst(1, 1).tier()).isEqualTo(RankTier.BRONZE_1);
    }

    @Test
    void aPlayerUnrankedLastSeasonStillWaitsForTheFifteenthBet() {
        for (int i = 0; i < 14; i++) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }

        assertThat(replayFirst(14, null).tier()).isEqualTo(RankTier.UNRANKED);
    }

    @Test
    void aWonBetNeverLowersTheBarEvenWhenAnExactHitLeavesTheWindow() {
        theAnalystsFifteenBets(2, 2, 1, 1);
        for (int i = 0; i < 10; i++) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }
        for (int i = 0; i < 60; i++) {
            bet(BetType.EXACT_SCORE, 2, 4);
        }

        for (int n = 16; n <= bets.size(); n++) {
            RankEngine.Result before = replayFirst(n - 1, null);
            RankEngine.Result after = replayFirst(n, null);
            if (after.division().equals(before.division())) {
                assertThat(after.bar()).as("bet %d", n).isGreaterThanOrEqualTo(before.bar());
            } else {
                assertThat(after.division()).as("bet %d", n).isGreaterThan(before.division());
            }
        }
    }

    @Test
    void aWonBetNeverLowersTheBarOfAPlayerCarriedAboveTheirForm() {
        for (int i = 0; i < 200; i++) {
            bet(BetType.EXACT_SCORE, i % 5 < 3 ? 2 : 0, 4);
        }
        int master = RankEngine.indexOf(RankTier.MASTER);

        for (int n = 2; n <= bets.size(); n++) {
            if (!bets.get(n - 1).won()) {
                continue;
            }
            RankEngine.Result before = replayFirst(n - 1, master);
            RankEngine.Result after = replayFirst(n, master);
            assertThat(after.division()).as("bet %d", n).isGreaterThanOrEqualTo(before.division());
            if (after.division().equals(before.division())) {
                assertThat(after.bar()).as("bet %d", n).isGreaterThanOrEqualTo(before.bar());
            }
        }
    }

    @Test
    void anExactHitLeavingTheWindowLowersTheBarNoFasterThanTheFormItLeavesBehind() {
        theAnalystsFifteenBets(2, 2, 1, 1);
        bet(BetType.EXACT_SCORE, 4, 4);
        for (int i = 0; i < 52; i++) {
            bet(BetType.CARDS, (i + 1) % 2, 1);
        }
        int leaving = 15 + 1 + 50;

        double whenTheHitLeaves = replayFirst(leaving, null).bar() - replayFirst(leaving - 1, null).bar();
        double theSameBetAfterIt = replayFirst(leaving + 2, null).bar() - replayFirst(leaving + 1, null).bar();

        assertThat(replayFirst(leaving + 2, null).division()).isEqualTo(replayFirst(leaving - 1, null).division());
        assertThat(whenTheHitLeaves).as("no extra drop on the bet that pushes the hit out")
                .isEqualTo(theSameBetAfterIt, within(0.5));
    }

    @Test
    void eachDayKeepsTheStateAfterItsLastBet() {
        theAnalystsFifteenBets(2, 2, 1, 1);

        RankEngine.Result result = replay(defaults());

        assertThat(result.days()).extracting(RankEngine.Day::settledCount)
                .as("fifteen hours from 20:00 Warsaw time span two calendar days")
                .containsExactly(4, 15);
    }
}
