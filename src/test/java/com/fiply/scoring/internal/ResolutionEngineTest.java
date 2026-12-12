package com.fiply.scoring.internal;

import com.fiply.groups.RulesetPoints;
import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.PredictionToScore;
import com.fiply.scoring.internal.port.FootballResultsPort.MatchResult;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import com.fiply.shared.game.PredictionOutcome;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ResolutionEngineTest {

    private static final RulesetPoints RULESET = new RulesetPoints(3, 1, 1, 1, 1, null);
    private static final UUID USER = UUID.randomUUID();

    private final ResolutionEngine engine = new ResolutionEngine();

    private BetOutcome resolveOne(PredictionToScore prediction, MatchResult result) {
        return engine.resolve(result, List.of(prediction), RULESET).getFirst();
    }

    private static MatchResult match(int home, int away, Set<Long> scorers, Set<Long> assists, int cards) {
        return new MatchResult(true, home, away, scorers, assists, !scorers.isEmpty(), !assists.isEmpty(), cards);
    }

    private static MatchResult matchWithGoals(int home, int away, boolean anyScorerGoal, boolean anyAssistedGoal) {
        return new MatchResult(true, home, away, Set.of(), Set.of(), anyScorerGoal, anyAssistedGoal, 0);
    }

    private static PredictionToScore prediction(BetType type, Integer home, Integer away, Long player, CardsBucket bucket) {
        return new PredictionToScore(UUID.randomUUID(), USER, type, home, away, player, bucket);
    }

    @Test
    void exactScore_exactHit_scoresExactPoints() {
        BetOutcome outcome = resolveOne(prediction(BetType.EXACT_SCORE, 2, 1, null, null),
                match(2, 1, Set.of(), Set.of(), 0));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.EXACT_HIT);
        assertThat(outcome.globalPoints()).isEqualTo(3);
    }

    @Test
    void exactScore_correctWinnerButWrongScore_scoresWinnerPoints() {
        BetOutcome outcome = resolveOne(prediction(BetType.EXACT_SCORE, 3, 1, null, null),
                match(2, 0, Set.of(), Set.of(), 0));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.WINNER_HIT);
        assertThat(outcome.globalPoints()).isEqualTo(1);
    }

    @Test
    void exactScore_bothDraws_scoresWinnerPoints() {
        BetOutcome outcome = resolveOne(prediction(BetType.EXACT_SCORE, 1, 1, null, null),
                match(2, 2, Set.of(), Set.of(), 0));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.WINNER_HIT);
    }

    @Test
    void exactScore_wrongWinner_misses() {
        BetOutcome outcome = resolveOne(prediction(BetType.EXACT_SCORE, 2, 1, null, null),
                match(0, 2, Set.of(), Set.of(), 0));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.MISS);
        assertThat(outcome.globalPoints()).isZero();
    }

    @Test
    void scorer_inScorers_hits() {
        BetOutcome outcome = resolveOne(prediction(BetType.SCORER, null, null, 7001L, null),
                match(1, 0, Set.of(7001L), Set.of(), 0));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.HIT);
        assertThat(outcome.globalPoints()).isEqualTo(1);
    }

    @Test
    void scorer_notInScorers_misses() {
        BetOutcome outcome = resolveOne(prediction(BetType.SCORER, null, null, 9999L, null),
                match(1, 0, Set.of(7001L), Set.of(), 0));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.MISS);
    }

    @Test
    void assist_inAssists_hits() {
        BetOutcome outcome = resolveOne(prediction(BetType.ASSIST, null, null, 8001L, null),
                match(1, 0, Set.of(7001L), Set.of(8001L), 0));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.HIT);
    }

    @Test
    void cards_matchingBucket_hits() {
        BetOutcome outcome = resolveOne(prediction(BetType.CARDS, null, null, null, CardsBucket.ONE_TO_FOUR),
                match(1, 0, Set.of(), Set.of(), 4));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.HIT);
    }

    @Test
    void cards_exactlyFive_isFiveOrMoreAndMissesOneToFour() {
        BetOutcome outcome = resolveOne(prediction(BetType.CARDS, null, null, null, CardsBucket.ONE_TO_FOUR),
                match(1, 0, Set.of(), Set.of(), 5));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.MISS);
    }

    @Test
    void noScorer_onlyAnOwnGoal_hits() {
        BetOutcome outcome = resolveOne(prediction(BetType.SCORER, null, null, null, null),
                matchWithGoals(1, 0, false, false));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.HIT);
        assertThat(outcome.globalPoints()).isEqualTo(1);
    }

    @Test
    void noScorer_aGoalCountedForScorers_missesEvenWithoutAKnownPlayer() {
        BetOutcome outcome = resolveOne(prediction(BetType.SCORER, null, null, null, null),
                matchWithGoals(1, 0, true, false));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.MISS);
    }

    @Test
    void noAssist_goalsWithoutAssists_hits() {
        BetOutcome outcome = resolveOne(prediction(BetType.ASSIST, null, null, null, null),
                matchWithGoals(2, 0, true, false));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.HIT);
    }

    @Test
    void noAssist_anAssistedGoal_misses() {
        BetOutcome outcome = resolveOne(prediction(BetType.ASSIST, null, null, null, null),
                matchWithGoals(2, 0, true, true));

        assertThat(outcome.outcome()).isEqualTo(PredictionOutcome.MISS);
    }

    @Test
    void cards_newBuckets_splitAtTwo() {
        assertThat(resolveOne(prediction(BetType.CARDS, null, null, null, CardsBucket.ZERO_TO_ONE),
                match(1, 0, Set.of(), Set.of(), 1)).outcome()).isEqualTo(PredictionOutcome.HIT);
        assertThat(resolveOne(prediction(BetType.CARDS, null, null, null, CardsBucket.TWO_TO_FOUR),
                match(1, 0, Set.of(), Set.of(), 1)).outcome()).isEqualTo(PredictionOutcome.MISS);
        assertThat(resolveOne(prediction(BetType.CARDS, null, null, null, CardsBucket.TWO_TO_FOUR),
                match(1, 0, Set.of(), Set.of(), 2)).outcome()).isEqualTo(PredictionOutcome.HIT);
    }

    @Test
    void cards_legacyNone_stillSettlesOnZero() {
        assertThat(resolveOne(prediction(BetType.CARDS, null, null, null, CardsBucket.NONE),
                match(0, 0, Set.of(), Set.of(), 0)).outcome()).isEqualTo(PredictionOutcome.HIT);
        assertThat(resolveOne(prediction(BetType.CARDS, null, null, null, CardsBucket.NONE),
                match(0, 0, Set.of(), Set.of(), 1)).outcome()).isEqualTo(PredictionOutcome.MISS);
    }
}
