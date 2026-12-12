package com.fiply.scoring.internal;

import com.fiply.football.FixtureStatus;
import com.fiply.groups.RulesetPoints;
import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.OpenMatchBets;
import com.fiply.predictions.PredictionToScore;
import com.fiply.scoring.internal.port.FootballResultsPort;
import com.fiply.scoring.internal.port.FootballResultsPort.MatchCard;
import com.fiply.scoring.internal.port.FootballResultsPort.MatchResult;
import com.fiply.scoring.internal.port.PredictionsPort;
import com.fiply.scoring.internal.port.RulesetPort;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.PredictionOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ScoringServiceTest {

    private static final long FIXTURE = 8001L;
    private static final UUID USER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-07T18:00:00Z");

    @Mock
    FootballResultsPort footballResultsPort;

    @Mock
    PredictionsPort predictionsPort;

    @Mock
    RulesetPort rulesetPort;

    private ScoringService service() {
        return new ScoringService(footballResultsPort, predictionsPort, rulesetPort, new ResolutionEngine(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private PredictionToScore exact(int home, int away) {
        return new PredictionToScore(UUID.randomUUID(), USER, BetType.EXACT_SCORE, home, away, null, null);
    }

    @Test
    void rescore_scoresFinishedFixtureAndAppliesOutcomes() {
        PredictionToScore prediction = exact(2, 1);
        when(footballResultsPort.result(FIXTURE)).thenReturn(Optional.of(new MatchResult(true, 2, 1, Set.of(), Set.of(), false, false, 0)));
        when(predictionsPort.findMatchPredictions(FIXTURE)).thenReturn(List.of(prediction));
        when(rulesetPort.defaultRuleset()).thenReturn(new RulesetPoints(3, 1, 1, 1, 1, null));

        service().rescore(FIXTURE);

        ArgumentCaptor<List<BetOutcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(predictionsPort).applyOutcomes(eq(FIXTURE), outcomes.capture());
        assertThat(outcomes.getValue()).containsExactly(
                new BetOutcome(prediction.predictionId(), PredictionOutcome.EXACT_HIT, 3, 3));
    }

    @Test
    void rescore_readsTheResultOnlyOnceItHoldsTheSettlementLock() {
        when(footballResultsPort.result(FIXTURE)).thenReturn(Optional.empty());

        service().rescore(FIXTURE);

        InOrder order = inOrder(predictionsPort, footballResultsPort);
        order.verify(predictionsPort).holdSettlementLock();
        order.verify(footballResultsPort).result(FIXTURE);
    }

    @Test
    void rescore_skipsWhenResultNotFinished() {
        when(footballResultsPort.result(FIXTURE)).thenReturn(Optional.of(new MatchResult(false, 0, 0, Set.of(), Set.of(), false, false, 0)));

        service().rescore(FIXTURE);

        verify(predictionsPort, never()).findMatchPredictions(anyLong());
        verify(predictionsPort, never()).applyOutcomes(anyLong(), any());
    }

    @Test
    void rescore_voidsFinishedFixtureWithoutScoreInsteadOfTreatingItAsGoalless() {
        PredictionToScore goalless = exact(0, 0);
        PredictionToScore draw = exact(1, 1);
        when(footballResultsPort.result(FIXTURE))
                .thenReturn(Optional.of(new MatchResult(true, null, null, Set.of(), Set.of(), false, false, 0)));
        when(predictionsPort.findMatchPredictions(FIXTURE)).thenReturn(List.of(goalless, draw));

        service().rescore(FIXTURE);

        ArgumentCaptor<List<BetOutcome>> outcomes = ArgumentCaptor.forClass(List.class);
        verify(predictionsPort).applyOutcomes(eq(FIXTURE), outcomes.capture());
        assertThat(outcomes.getValue()).containsExactly(
                BetOutcome.voided(goalless.predictionId()),
                BetOutcome.voided(draw.predictionId()));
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
                BetOutcome.voided(exact.predictionId()),
                BetOutcome.voided(scorer.predictionId()));
    }

    @Test
    void unsettledMatches_listsOldOpenBetsWithTheMatchAndWhetherSettlingNowHelps() {
        OffsetDateTime kickoff = NOW.minus(Duration.ofHours(5)).atOffset(ZoneOffset.UTC);
        when(predictionsPort.openMatchBetsKickedOffBefore(NOW.minus(Duration.ofHours(3)), 200)).thenReturn(List.of(
                new OpenMatchBets(FIXTURE, 4), new OpenMatchBets(8002L, 2), new OpenMatchBets(8003L, 1)));
        when(footballResultsPort.matches(List.of(FIXTURE, 8002L, 8003L))).thenReturn(List.of(
                new MatchCard(FIXTURE, 39, "Arsenal", "Chelsea", kickoff, FixtureStatus.FINISHED),
                new MatchCard(8002L, 39, "Leeds", "Everton", kickoff, FixtureStatus.LIVE)));

        List<UnsettledMatch> unsettled = service().unsettledMatches();

        assertThat(unsettled).extracting(UnsettledMatch::fixtureApiId).containsExactly(FIXTURE, 8002L, 8003L);
        assertThat(unsettled).extracting(UnsettledMatch::settleable).containsExactly(true, false, false);
        assertThat(unsettled.getFirst().openBets()).isEqualTo(4);
        assertThat(unsettled.getFirst().home()).isEqualTo("Arsenal");
        assertThat(unsettled.getLast().status()).as("gone from the catalogue").isNull();
    }
}
