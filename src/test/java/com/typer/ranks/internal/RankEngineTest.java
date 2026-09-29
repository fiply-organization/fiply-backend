package com.typer.ranks.internal;

import com.typer.ranks.RankTier;
import com.typer.shared.game.BetType;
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
        return new RankProperties(50, 15,
                Map.of(BetType.EXACT_SCORE, 2900, BetType.SCORER, 3200, BetType.ASSIST, 1800, BetType.CARDS, 5400),
                targetMin, 0.9, 4.0, 0.5, 1.0, 100, 0.5, RankTier.GOLD_5, 50, 75, 8, 100,
                new RankProperties.Season("Europe/Warsaw", List.of(1L, 4L, 9L), Duration.ofDays(4), "0 30 5 * * *"));
    }

    private final List<RankEngine.Bet> bets = new ArrayList<>();

    private void bet(BetType type, int points, int max) {
        bets.add(new RankEngine.Bet(UUID.randomUUID(), type, points, max, START.plusHours(bets.size())));
    }

    private void placementBasket(int exact1, int exact2, int exact3, int exact4) {
        bet(BetType.EXACT_SCORE, exact1, 4);
        bet(BetType.EXACT_SCORE, exact2, 4);
        bet(BetType.EXACT_SCORE, exact3, 4);
        bet(BetType.EXACT_SCORE, exact4, 4);
    }

    private RankEngine.Result replay(RankProperties properties) {
        return new RankEngine(properties).replay(List.copyOf(bets), WARSAW);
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
    void legendIsTheTopAndItsBarNeverPassesTheCap() {
        for (int i = 0; i < 400; i++) {
            bet(BetType.EXACT_SCORE, 4, 4);
        }

        RankEngine.Result result = replay(properties(-100.0));

        assertThat(result.tier()).isEqualTo(RankTier.MASTER);
        assertThat(result.bar()).isLessThanOrEqualTo(100.0);
        assertThat(result.changes()).noneMatch(change -> change.from() != null
                && change.from() == RankEngine.LEGEND && change.direction() == RankDirection.UP);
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
    void eachDayKeepsTheStateAfterItsLastBet() {
        theAnalystsFifteenBets(2, 2, 1, 1);

        RankEngine.Result result = replay(defaults());

        assertThat(result.days()).extracting(RankEngine.Day::settledCount)
                .as("fifteen hours from 20:00 Warsaw time span two calendar days")
                .containsExactly(4, 15);
    }
}
