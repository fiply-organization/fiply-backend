package com.typer.scoring.internal;

import com.typer.groups.RulesetPoints;
import com.typer.predictions.BetOutcome;
import com.typer.predictions.PredictionToScore;
import com.typer.scoring.internal.port.FootballResultsPort;
import com.typer.scoring.internal.port.FootballResultsPort.MatchResult;
import com.typer.scoring.internal.port.PredictionsPort;
import com.typer.scoring.internal.port.RulesetPort;
import com.typer.shared.game.BetType;
import com.typer.shared.game.PredictionOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScoringServiceTest {

    private static final long FIXTURE = 8001L;
    private static final UUID USER = UUID.randomUUID();

    @Mock
    FootballResultsPort footballResultsPort;

    @Mock
    PredictionsPort predictionsPort;

    @Mock
    RulesetPort rulesetPort;

    private ScoringService service() {
        return new ScoringService(footballResultsPort, predictionsPort, rulesetPort, new ResolutionEngine());
    }

    private PredictionToScore exact(int home, int away) {
        return new PredictionToScore(UUID.randomUUID(), USER, BetType.EXACT_SCORE, home, away, null, null);
    }

    @Test
    void rescore_scoresFinishedFixtureAndAppliesOutcomes() {
        PredictionToScore prediction = exact(2, 1);
        when(footballResultsPort.result(FIXTURE)).thenReturn(Optional.of(new MatchResult(true, 2, 1, Set.of(), Set.of(), 0)));
        when(predictionsPort.findMatchPredictions(FIXTURE)).thenReturn(List.of(prediction));
        when(rulesetPort.defaultRuleset()).thenReturn(new RulesetPoints(3, 1, 1, 1, 1, null));

        service().rescore(FIXTURE);

        ArgumentCaptor<List<BetOutcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(predictionsPort).applyOutcomes(eq(FIXTURE), outcomes.capture());
        assertThat(outcomes.getValue()).containsExactly(
                new BetOutcome(prediction.predictionId(), PredictionOutcome.EXACT_HIT, 3));
    }

    @Test
    void aPostponedFixtureVoidsEveryBet() {
        PredictionToScore prediction = exact(2, 1);
        when(footballResultsPort.isPostponed(FIXTURE)).thenReturn(true);
        when(predictionsPort.findMatchPredictions(FIXTURE)).thenReturn(List.of(prediction));

        service().voidPostponed(FIXTURE);

        ArgumentCaptor<List<BetOutcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(predictionsPort).applyOutcomes(eq(FIXTURE), outcomes.capture());
        assertThat(outcomes.getValue()).containsExactly(
                new BetOutcome(prediction.predictionId(), PredictionOutcome.VOID, 0));
    }

    @Test
    void aPostponementHeardAfterTheFixtureCameBackVoidsNothing() {
        when(footballResultsPort.isPostponed(FIXTURE)).thenReturn(false);

        service().voidPostponed(FIXTURE);

        verify(predictionsPort, never()).applyOutcomes(anyLong(), any());
    }

    @Test
    void rescore_skipsWhenResultNotFinished() {
        when(footballResultsPort.result(FIXTURE)).thenReturn(Optional.of(new MatchResult(false, 0, 0, Set.of(), Set.of(), 0)));

        service().rescore(FIXTURE);

        verify(predictionsPort, never()).findMatchPredictions(anyLong());
        verify(predictionsPort, never()).applyOutcomes(anyLong(), any());
    }

    @Test
    void rescore_voidsFinishedFixtureWithoutScoreInsteadOfTreatingItAsGoalless() {
        PredictionToScore goalless = exact(0, 0);
        PredictionToScore draw = exact(1, 1);
        when(footballResultsPort.result(FIXTURE))
                .thenReturn(Optional.of(new MatchResult(true, null, null, Set.of(), Set.of(), 0)));
        when(predictionsPort.findMatchPredictions(FIXTURE)).thenReturn(List.of(goalless, draw));

        service().rescore(FIXTURE);

        ArgumentCaptor<List<BetOutcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(predictionsPort).applyOutcomes(eq(FIXTURE), outcomes.capture());
        assertThat(outcomes.getValue()).containsExactly(
                new BetOutcome(goalless.predictionId(), PredictionOutcome.VOID, 0),
                new BetOutcome(draw.predictionId(), PredictionOutcome.VOID, 0));
        verify(rulesetPort, never()).defaultRuleset();
    }

    @Test
    void rescore_skipsWhenNoSnapshot() {
        when(footballResultsPort.result(FIXTURE)).thenReturn(Optional.empty());

        service().rescore(FIXTURE);

        verify(predictionsPort, never()).applyOutcomes(anyLong(), any());
    }

    @Test
    void voidFixture_appliesVoidToEveryPrediction() {
        PredictionToScore exact = exact(2, 1);
        PredictionToScore scorer = new PredictionToScore(UUID.randomUUID(), USER, BetType.SCORER, null, null, 7001L, null);
        when(predictionsPort.findMatchPredictions(FIXTURE)).thenReturn(List.of(exact, scorer));

        service().voidFixture(FIXTURE);

        ArgumentCaptor<List<BetOutcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(predictionsPort).applyOutcomes(eq(FIXTURE), outcomes.capture());
        assertThat(outcomes.getValue()).containsExactly(
                new BetOutcome(exact.predictionId(), PredictionOutcome.VOID, 0),
                new BetOutcome(scorer.predictionId(), PredictionOutcome.VOID, 0));
    }
}
