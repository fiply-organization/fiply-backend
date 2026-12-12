package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PickCounts;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PredictionDistributionServiceTest {

    private static final long FIXTURE = 555L;
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-07-06T18:30:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    CurrentUserPort currentUserPort;

    @Mock
    DemoPlayers demoPlayers;

    private PredictionDistributionService service() {
        return new PredictionDistributionService(repository, fixturePort, new PredictionLock(CLOCK),
                currentUserPort, new FixturePickTallies(repository, demoPlayers));
    }

    private void kickedOff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 1001L, 2026, NOW.minusMinutes(30), false, false)));
    }

    private void stubMarkets() {
        when(repository.countExactScorePicks(FIXTURE, List.of())).thenReturn(List.of(
                new PickCounts.ExactScore(3, 1, 128L),
                new PickCounts.ExactScore(2, 1, 96L),
                new PickCounts.ExactScore(1, 0, 64L),
                new PickCounts.ExactScore(0, 0, 17L)));
        when(repository.countPlayerPicks(FIXTURE, BetType.SCORER, List.of())).thenReturn(List.of(
                new PickCounts.Player(7001L, 40L),
                new PickCounts.Player(7002L, 10L)));
        when(repository.countPlayerPicks(FIXTURE, BetType.ASSIST, List.of())).thenReturn(List.of());
        when(repository.countCardsPicks(FIXTURE, List.of())).thenReturn(List.of(
                new PickCounts.Cards(CardsBucket.ONE_TO_FOUR, 30L),
                new PickCounts.Cards(CardsBucket.NONE, 10L)));
    }

    @Test
    void beforeKickoff_reportsUnlockedAndHidesEverything() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 1001L, 2026, NOW.plusHours(2), true, false)));

        PredictionDistribution distribution = service().distribution(FIXTURE, null);

        assertThat(distribution.locked()).isFalse();
        assertThat(distribution.markets()).isEmpty();
        verifyNoInteractions(repository);
        verify(fixturePort, never()).matchTruth(FIXTURE);
    }

    @Test
    void unknownFixture_isRejectedBeforeAnythingIsRead() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().distribution(FIXTURE, null))
                .isInstanceOf(FixtureNotFoundException.class);

        verifyNoInteractions(repository);
    }

    @Test
    void afterKickoff_listsTopThreeOptionsWithPercentagesOfTheWholeMarket() {
        kickedOff();
        stubMarkets();
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.empty());
        when(fixturePort.playerNames(eq(FIXTURE), anyCollection()))
                .thenReturn(Map.of(7001L, "R. Lewandowski", 7002L, "Lamine Yamal"));

        PredictionDistribution distribution = service().distribution(FIXTURE, null);

        assertThat(distribution.locked()).isTrue();
        PredictionDistribution.MarketDistribution exact = market(distribution, BetType.EXACT_SCORE);
        assertThat(exact.totalCount()).isEqualTo(305L);
        assertThat(exact.options()).hasSize(3);
        assertThat(exact.options().getFirst().homeGoals()).isEqualTo(3);
        assertThat(exact.options().getFirst().awayGoals()).isEqualTo(1);
        assertThat(exact.options().getFirst().count()).isEqualTo(128L);
        assertThat(exact.options().getFirst().percent()).isEqualTo(42);
    }

    @Test
    void marketNobodyBetOn_isLeftOutEntirely() {
        kickedOff();
        stubMarkets();
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.empty());
        when(fixturePort.playerNames(eq(FIXTURE), anyCollection())).thenReturn(Map.of());

        PredictionDistribution distribution = service().distribution(FIXTURE, null);

        assertThat(distribution.markets())
                .extracting(PredictionDistribution.MarketDistribution::betType)
                .containsExactly(BetType.EXACT_SCORE, BetType.SCORER, BetType.CARDS);
    }

    private void fourScorersAndNothingElse() {
        when(repository.countExactScorePicks(FIXTURE, List.of())).thenReturn(List.of());
        when(repository.countPlayerPicks(FIXTURE, BetType.SCORER, List.of())).thenReturn(List.of(
                new PickCounts.Player(7001L, 40L),
                new PickCounts.Player(7002L, 30L),
                new PickCounts.Player(7003L, 20L),
                new PickCounts.Player(7004L, 10L)));
        when(repository.countPlayerPicks(FIXTURE, BetType.ASSIST, List.of())).thenReturn(List.of());
        when(repository.countCardsPicks(FIXTURE, List.of())).thenReturn(List.of());
        when(fixturePort.playerNames(eq(FIXTURE), anyCollection())).thenReturn(Map.of());
    }

    @Test
    void theActualScorerIsListedEvenWhenNobodyBackedHim() {
        kickedOff();
        fourScorersAndNothingElse();
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(new FixturePort.MatchTruth(
                1, 0, Set.of(9999L), Set.of(), true, false, 0)));

        PredictionDistribution.MarketDistribution scorers =
                market(service().distribution(FIXTURE, null), BetType.SCORER);

        assertThat(scorers.options())
                .as("a card that drops the scorer because he was unpopular cannot show what happened")
                .extracting(option -> option.player().id())
                .containsExactly(7001L, 7002L, 7003L, 9999L);
        assertThat(scorers.options().getLast())
                .satisfies(option -> {
                    assertThat(option.live()).isTrue();
                    assertThat(option.count()).as("zero is a real count").isZero();
                    assertThat(option.percent()).isZero();
                });
        assertThat(scorers.totalCount()).as("totalCount stays the count of real bets").isEqualTo(100L);
    }

    @Test
    void myOwnBetIsListedEvenWhenItIsTheLeastPopularOne() {
        kickedOff();
        fourScorersAndNothingElse();
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.empty());
        UUID me = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(me);
        when(repository.findByUserIdAndFixtureApiId(me, FIXTURE))
                .thenReturn(List.of(UserPrediction.scorer(me, FIXTURE, 7004L)));

        PredictionDistribution.MarketDistribution scorers =
                market(service().distribution(FIXTURE, null), BetType.SCORER);

        assertThat(scorers.options())
                .as("the footer of this very card shows the bet, so a bar that hides it contradicts it")
                .filteredOn(PredictionDistribution.MarketOption::me)
                .singleElement()
                .satisfies(option -> {
                    assertThat(option.player().id()).isEqualTo(7004L);
                    assertThat(option.count()).isEqualTo(10L);
                });
    }

    @Test
    void liveMarkerFollowsTheCurrentTruthOfTheMatch() {
        kickedOff();
        stubMarkets();
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(new FixturePort.MatchTruth(
                1, 0, Set.of(7002L), Set.of(), true, false, 0)));
        when(fixturePort.playerNames(eq(FIXTURE), anyCollection()))
                .thenReturn(Map.of(7001L, "R. Lewandowski", 7002L, "Lamine Yamal"));

        PredictionDistribution distribution = service().distribution(FIXTURE, null);

        assertThat(liveOptions(market(distribution, BetType.EXACT_SCORE)))
                .as("1:0 is the score right now, and it is the third most popular bet")
                .containsExactly(2);
        assertThat(liveOptions(market(distribution, BetType.SCORER)))
                .as("the second option is the player who has already scored")
                .containsExactly(1);
        assertThat(liveOptions(market(distribution, BetType.CARDS)))
                .as("no cards yet, so the old NONE bucket and the new ZERO_TO_ONE are both true")
                .containsExactly(1, 2);
        assertThat(market(distribution, BetType.CARDS).options().get(2).cardsBucket())
                .isEqualTo(CardsBucket.ZERO_TO_ONE);
    }

    @Test
    void whatTheMatchSaysIsAppendedToEveryMarketThatWouldHaveMissedIt() {
        kickedOff();
        stubMarkets();
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(new FixturePort.MatchTruth(
                4, 4, Set.of(9999L), Set.of(), true, false, 6)));
        when(fixturePort.playerNames(eq(FIXTURE), anyCollection()))
                .thenReturn(Map.of(7001L, "R. Lewandowski", 7002L, "Lamine Yamal"));

        PredictionDistribution distribution = service().distribution(FIXTURE, null);

        assertThat(market(distribution, BetType.EXACT_SCORE).options())
                .as("4:4 is nobody's bet, and it is still the score the card has to show")
                .filteredOn(PredictionDistribution.MarketOption::live)
                .singleElement()
                .satisfies(option -> {
                    assertThat(option.homeGoals()).isEqualTo(4);
                    assertThat(option.awayGoals()).isEqualTo(4);
                    assertThat(option.count()).isZero();
                });
        assertThat(market(distribution, BetType.SCORER).options())
                .filteredOn(PredictionDistribution.MarketOption::live)
                .singleElement()
                .satisfies(option -> assertThat(option.player().id()).isEqualTo(9999L));
        assertThat(market(distribution, BetType.CARDS).options())
                .filteredOn(PredictionDistribution.MarketOption::live)
                .singleElement()
                .satisfies(option -> assertThat(option.cardsBucket()).isEqualTo(CardsBucket.FIVE_OR_MORE));
        assertThat(market(distribution, BetType.EXACT_SCORE).totalCount())
                .as("an appended option never inflates the denominator")
                .isEqualTo(305L);
    }

    @Test
    void noScorerIsAnOptionWithoutAPlayerAndIsLiveWhileNoCountedGoalHasFallen() {
        kickedOff();
        when(repository.countExactScorePicks(FIXTURE, List.of())).thenReturn(List.of());
        when(repository.countPlayerPicks(FIXTURE, BetType.SCORER, List.of())).thenReturn(List.of(
                new PickCounts.Player(7001L, 40L),
                new PickCounts.Player(null, 10L)));
        when(repository.countPlayerPicks(FIXTURE, BetType.ASSIST, List.of())).thenReturn(List.of(
                new PickCounts.Player(8001L, 5L)));
        when(repository.countCardsPicks(FIXTURE, List.of())).thenReturn(List.of());
        when(fixturePort.playerNames(eq(FIXTURE), anyCollection())).thenReturn(Map.of());
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(new FixturePort.MatchTruth(
                1, 0, Set.of(), Set.of(), false, false, 0)));
        UUID me = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(me);
        when(repository.findByUserIdAndFixtureApiId(me, FIXTURE))
                .thenReturn(List.of(UserPrediction.nobody(me, FIXTURE, BetType.SCORER)));

        PredictionDistribution distribution = service().distribution(FIXTURE, null);

        assertThat(market(distribution, BetType.SCORER).options())
                .as("1:0 from an own goal: nobody has scored a goal that counts for scorers")
                .filteredOn(PredictionDistribution.MarketOption::nobody)
                .singleElement()
                .satisfies(option -> {
                    assertThat(option.player()).isNull();
                    assertThat(option.count()).isEqualTo(10L);
                    assertThat(option.live()).isTrue();
                    assertThat(option.me()).isTrue();
                });
        assertThat(market(distribution, BetType.ASSIST).options())
                .as("nobody backed no assist, yet it is what the match says, so it is listed")
                .filteredOn(PredictionDistribution.MarketOption::nobody)
                .singleElement()
                .satisfies(option -> {
                    assertThat(option.count()).isZero();
                    assertThat(option.live()).isTrue();
                    assertThat(option.me()).isFalse();
                });
    }

    @Test
    void anOldCardsBucketNobodyPickedIsNotListedEvenWhenItIsTrue() {
        kickedOff();
        when(repository.countExactScorePicks(FIXTURE, List.of())).thenReturn(List.of());
        when(repository.countPlayerPicks(FIXTURE, BetType.SCORER, List.of())).thenReturn(List.of());
        when(repository.countPlayerPicks(FIXTURE, BetType.ASSIST, List.of())).thenReturn(List.of());
        when(repository.countCardsPicks(FIXTURE, List.of())).thenReturn(List.of(
                new PickCounts.Cards(CardsBucket.TWO_TO_FOUR, 20L)));
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(new FixturePort.MatchTruth(
                0, 0, Set.of(), Set.of(), false, false, 3)));
        UUID me = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(me);
        when(repository.findByUserIdAndFixtureApiId(me, FIXTURE)).thenReturn(List.of());

        PredictionDistribution.MarketDistribution cards = market(service().distribution(FIXTURE, null), BetType.CARDS);

        assertThat(cards.options())
                .extracting(PredictionDistribution.MarketOption::cardsBucket)
                .containsExactly(CardsBucket.TWO_TO_FOUR);
        assertThat(cards.options().getFirst().live()).isTrue();
    }

    @Test
    void playerOptionsCarryResolvedNames() {
        kickedOff();
        stubMarkets();
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.empty());
        when(fixturePort.playerNames(eq(FIXTURE), anyCollection()))
                .thenReturn(Map.of(7001L, "R. Lewandowski", 7002L, "Lamine Yamal"));

        PredictionDistribution.MarketOption top = market(distribution(), BetType.SCORER).options().getFirst();

        assertThat(top.player().id()).isEqualTo(7001L);
        assertThat(top.player().name()).isEqualTo("R. Lewandowski");
        assertThat(top.percent()).isEqualTo(80);
    }

    private PredictionDistribution distribution() {
        return service().distribution(FIXTURE, null);
    }

    private static PredictionDistribution.MarketDistribution market(PredictionDistribution distribution, BetType type) {
        return distribution.markets().stream()
                .filter(market -> market.betType() == type)
                .findFirst()
                .orElseThrow();
    }

    private static List<Integer> liveOptions(PredictionDistribution.MarketDistribution market) {
        List<Integer> indexes = new java.util.ArrayList<>();
        for (int i = 0; i < market.options().size(); i++) {
            if (market.options().get(i).live()) {
                indexes.add(i);
            }
        }
        return indexes;
    }
}
