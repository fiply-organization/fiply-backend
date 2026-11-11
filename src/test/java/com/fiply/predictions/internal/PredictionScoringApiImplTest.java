package com.fiply.predictions.internal;

import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.PredictionToScore;
import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.ScoredPrediction;
import com.fiply.predictions.internal.domain.UserPointsTotal;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.PredictionOutcome;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PredictionScoringApiImplTest {

    private static final long FIXTURE = 555L;
    private static final UUID USER_A = UUID.randomUUID();
    private static final UUID USER_B = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-07-06T12:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private PredictionScoringApiImpl service() {
        return new PredictionScoringApiImpl(repository, eventPublisher, CLOCK);
    }

    private static ScoredPrediction pending(UUID userId) {
        return new ScoredPrediction(UUID.randomUUID(), userId, null, 0, 0);
    }

    @Test
    void applyOutcomes_writesOutcomesAndPublishesAbsoluteTotalPerUser() {
        ScoredPrediction exact = pending(USER_A);
        ScoredPrediction scorer = pending(USER_B);
        when(repository.findScoresByFixtureApiId(FIXTURE)).thenReturn(List.of(exact, scorer));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of(
                new UserPointsTotal(USER_A, 3L), new UserPointsTotal(USER_B, 0L)));

        service().applyOutcomes(FIXTURE, List.of(
                new BetOutcome(exact.id(), PredictionOutcome.EXACT_HIT, 3, 4),
                new BetOutcome(scorer.id(), PredictionOutcome.MISS, 0, 2)));

        verify(repository).applyScoring(List.of(exact.id()), PredictionOutcome.EXACT_HIT, PredictionResult.WON, 3, 4,
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
        verify(repository).applyScoring(List.of(scorer.id()), PredictionOutcome.MISS, PredictionResult.LOST, 0, 2,
                OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
        ArgumentCaptor<UserPointsRecalculatedEvent> events = ArgumentCaptor.forClass(UserPointsRecalculatedEvent.class);
        verify(eventPublisher, times(2)).publishEvent(events.capture());
        assertThat(events.getAllValues())
                .containsExactlyInAnyOrder(
                        new UserPointsRecalculatedEvent(USER_A, 3, NOW),
                        new UserPointsRecalculatedEvent(USER_B, 0, NOW));
    }

    @Test
    void applyOutcomes_betsWithTheSameScoreShareOneStatement() {
        ScoredPrediction first = pending(USER_A);
        ScoredPrediction second = pending(USER_B);
        when(repository.findScoresByFixtureApiId(FIXTURE)).thenReturn(List.of(first, second));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of());

        service().applyOutcomes(FIXTURE, List.of(
                new BetOutcome(first.id(), PredictionOutcome.MISS, 0, 4),
                new BetOutcome(second.id(), PredictionOutcome.MISS, 0, 4)));

        verify(repository, times(1)).applyScoring(any(), any(), any(), anyInt(), anyInt(), any());
        verify(repository).applyScoring(List.of(first.id(), second.id()), PredictionOutcome.MISS,
                PredictionResult.LOST, 0, 4, OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
    }

    @Test
    void applyOutcomes_alreadyScoredBetsWriteAndPublishNothing() {
        ScoredPrediction scored = new ScoredPrediction(UUID.randomUUID(), USER_A, PredictionOutcome.EXACT_HIT, 3, 4);
        when(repository.findScoresByFixtureApiId(FIXTURE)).thenReturn(List.of(scored));

        service().applyOutcomes(FIXTURE, List.of(new BetOutcome(scored.id(), PredictionOutcome.EXACT_HIT, 3, 4)));

        verify(repository, never()).applyScoring(any(), any(), any(), anyInt(), anyInt(), any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void applyOutcomes_countsTheHitsAmongTheBetsThatWereScored() {
        ScoredPrediction exact = pending(USER_A);
        ScoredPrediction scorer = pending(USER_A);
        ScoredPrediction assist = pending(USER_A);
        ScoredPrediction cards = pending(USER_A);
        when(repository.findScoresByFixtureApiId(FIXTURE)).thenReturn(List.of(exact, scorer, assist, cards));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of());

        service().applyOutcomes(FIXTURE, List.of(
                new BetOutcome(exact.id(), PredictionOutcome.WINNER_HIT, 2, 4),
                new BetOutcome(scorer.id(), PredictionOutcome.HIT, 2, 2),
                new BetOutcome(assist.id(), PredictionOutcome.MISS, 0, 2),
                new BetOutcome(cards.id(), PredictionOutcome.VOID, 0, 0)));

        assertThat(settled().byUser().get(USER_A))
                .as("a voided bet is neither a hit nor a miss, so it leaves the count")
                .isEqualTo(new FixtureSettled.Settlement(4, false, 2, 3, false, false));
    }

    @Test
    void applyOutcomes_everyBetAtFullPointsIsAPerfectMatch() {
        ScoredPrediction exact = pending(USER_A);
        ScoredPrediction winnerOnly = pending(USER_B);
        when(repository.findScoresByFixtureApiId(FIXTURE)).thenReturn(List.of(exact, winnerOnly));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of());

        service().applyOutcomes(FIXTURE, List.of(
                new BetOutcome(exact.id(), PredictionOutcome.EXACT_HIT, 4, 4),
                new BetOutcome(winnerOnly.id(), PredictionOutcome.WINNER_HIT, 2, 4)));

        FixtureSettled settled = settled();
        assertThat(settled.byUser().get(USER_A).perfect()).isTrue();
        assertThat(settled.byUser().get(USER_B).perfect())
                .as("only the winner of an exact-score bet is a hit, but not the full set")
                .isFalse();
        assertThat(settled.byUser().get(USER_B).hits()).isEqualTo(1);
    }

    @Test
    void applyOutcomes_changingAnAlreadyScoredBetIsACorrection() {
        ScoredPrediction scored = new ScoredPrediction(UUID.randomUUID(), USER_A, PredictionOutcome.EXACT_HIT, 4, 4);
        ScoredPrediction fresh = pending(USER_B);
        when(repository.findScoresByFixtureApiId(FIXTURE)).thenReturn(List.of(scored, fresh));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of());

        service().applyOutcomes(FIXTURE, List.of(
                new BetOutcome(scored.id(), PredictionOutcome.MISS, 0, 4),
                new BetOutcome(fresh.id(), PredictionOutcome.MISS, 0, 4)));

        FixtureSettled settled = settled();
        assertThat(settled.byUser().get(USER_A).corrected()).isTrue();
        assertThat(settled.byUser().get(USER_B).corrected())
                .as("the first settlement of a bet is not a correction")
                .isFalse();
    }

    private FixtureSettled settled() {
        ArgumentCaptor<FixtureSettled> captor = ArgumentCaptor.forClass(FixtureSettled.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    @Test
    void findMatchPredictions_mapsToScoringView() {
        UserPrediction exact = UserPrediction.exactScore(USER_A, FIXTURE, 2, 1);
        when(repository.findByFixtureApiId(FIXTURE)).thenReturn(List.of(exact));

        List<PredictionToScore> result = service().findMatchPredictions(FIXTURE);

        assertThat(result).containsExactly(new PredictionToScore(
                exact.getId(), USER_A, BetType.EXACT_SCORE, 2, 1, null, null));
    }
}
