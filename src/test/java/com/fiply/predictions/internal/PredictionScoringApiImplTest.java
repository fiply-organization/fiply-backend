package com.fiply.predictions.internal;

import com.fiply.predictions.BetOutcome;
import com.fiply.predictions.PredictionToScore;
import com.fiply.predictions.internal.domain.PredictionResult;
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
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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

    @Test
    void applyOutcomes_writesOutcomesAndPublishesAbsoluteTotalPerUser() {
        UserPrediction exact = UserPrediction.exactScore(USER_A, FIXTURE, 2, 1);
        UserPrediction scorer = UserPrediction.scorer(USER_B, FIXTURE, 4003);
        when(repository.findByFixtureApiId(FIXTURE)).thenReturn(List.of(exact, scorer));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of(
                new UserPointsTotal(USER_A, 3L), new UserPointsTotal(USER_B, 0L)));

        service().applyOutcomes(FIXTURE, List.of(
                new BetOutcome(exact.getId(), PredictionOutcome.EXACT_HIT, 3, 4),
                new BetOutcome(scorer.getId(), PredictionOutcome.MISS, 0, 2)));

        assertThat(exact.getOutcome()).isEqualTo(PredictionOutcome.EXACT_HIT);
        assertThat(exact.getResult()).isEqualTo(PredictionResult.WON);
        assertThat(exact.getGlobalPoints()).isEqualTo(3);
        assertThat(scorer.getResult()).isEqualTo(PredictionResult.LOST);
        assertThat(scorer.getGlobalPoints()).isZero();

        ArgumentCaptor<UserPointsRecalculatedEvent> events = ArgumentCaptor.forClass(UserPointsRecalculatedEvent.class);
        verify(eventPublisher, times(2)).publishEvent(events.capture());
        assertThat(events.getAllValues())
                .containsExactlyInAnyOrder(
                        new UserPointsRecalculatedEvent(USER_A, 3, NOW),
                        new UserPointsRecalculatedEvent(USER_B, 0, NOW));
    }

    @Test
    void applyOutcomes_isRerunnable_producingSameState() {
        UserPrediction exact = UserPrediction.exactScore(USER_A, FIXTURE, 2, 1);
        when(repository.findByFixtureApiId(FIXTURE)).thenReturn(List.of(exact));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of(new UserPointsTotal(USER_A, 3L)));
        List<BetOutcome> outcomes = List.of(new BetOutcome(exact.getId(), PredictionOutcome.EXACT_HIT, 3, 4));

        service().applyOutcomes(FIXTURE, outcomes);
        service().applyOutcomes(FIXTURE, outcomes);

        assertThat(exact.getGlobalPoints()).isEqualTo(3);
        assertThat(exact.getResult()).isEqualTo(PredictionResult.WON);
    }

    @Test
    void applyOutcomes_aCorrectionKeepsTheOriginalSettlementStamp() {
        UserPrediction exact = UserPrediction.exactScore(USER_A, FIXTURE, 2, 1);
        when(repository.findByFixtureApiId(FIXTURE)).thenReturn(List.of(exact));
        when(repository.sumGlobalPointsByUserIds(any())).thenReturn(List.of(new UserPointsTotal(USER_A, 3L)));
        service().applyOutcomes(FIXTURE, List.of(new BetOutcome(exact.getId(), PredictionOutcome.EXACT_HIT, 3, 4)));
        OffsetDateTime firstSettlement = exact.getSettledAt();

        Clock threeDaysLater = Clock.fixed(NOW.plus(Duration.ofDays(3)), ZoneOffset.UTC);
        new PredictionScoringApiImpl(repository, eventPublisher, threeDaysLater)
                .applyOutcomes(FIXTURE, List.of(new BetOutcome(exact.getId(), PredictionOutcome.MISS, 0, 4)));

        assertThat(firstSettlement).isEqualTo(OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC));
        assertThat(exact.getResult()).isEqualTo(PredictionResult.LOST);
        assertThat(exact.getSettledAt())
                .as("a correction must not drag an old bet back into the recent-settled window")
                .isEqualTo(firstSettlement);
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
