package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.PredictionResult;
import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.shared.game.BetType;
import com.fiply.shared.game.PredictionOutcome;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PredictionResultQueryTest {

    private static final OffsetDateTime SETTLED_AT = OffsetDateTime.parse("2026-08-01T12:00:00Z");

    private static final long FIXTURE = 8001L;
    private static final long LEAGUE = 1001L;
    private static final UUID USER = UUID.randomUUID();
    private static final Clock CLOCK = Clock.fixed(java.time.Instant.parse("2026-07-06T12:00:00Z"), ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    CompetitionPort competitionPort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    CurrentUserPort currentUserPort;

    private PredictionQueryService service() {
        return new PredictionQueryService(repository, fixturePort, competitionPort, groupContextPort, currentUserPort, new PredictionLock(CLOCK), CLOCK);
    }

    private UserPrediction scoredExact() {
        UserPrediction prediction = UserPrediction.exactScore(USER, FIXTURE, 2, 1);
        prediction.applyScoring(PredictionOutcome.EXACT_HIT, PredictionResult.WON, 3, 4, SETTLED_AT);
        return prediction;
    }

    private UserPrediction scoredScorer() {
        UserPrediction prediction = UserPrediction.scorer(USER, FIXTURE, 7001);
        prediction.applyScoring(PredictionOutcome.HIT, PredictionResult.WON, 1, 1, SETTLED_AT);
        return prediction;
    }

    private UserPrediction voidedScorer() {
        UserPrediction prediction = UserPrediction.scorer(USER, FIXTURE, 7001);
        prediction.applyScoring(PredictionOutcome.VOID, PredictionResult.VOID, 0, 0, SETTLED_AT);
        return prediction;
    }

    @Test
    void predictionResult_returnsBetsAndTotal() {
        when(fixturePort.fixtureOutcome(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureOutcome(LEAGUE, 2, 1, null, null)));
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndFixtureApiId(USER, FIXTURE)).thenReturn(List.of(scoredExact(), scoredScorer()));
        when(fixturePort.playerNames(FIXTURE, Set.of(7001L))).thenReturn(Map.of(7001L, "R. Lewandowski"));

        PredictionResultView result = service().predictionResult(FIXTURE);

        assertThat(result.actualScore()).isEqualTo(new PredictionResultView.ActualScore(2, 1, null, null));
        assertThat(result.totalGlobalPoints()).isEqualTo(4);
        assertThat(result.bets()).containsExactly(
                new PredictionResultView.BetResult("EXACT_SCORE", "2:1", null, false,
                        PredictionOutcome.EXACT_HIT, PredictionResult.WON, 3),
                new PredictionResultView.BetResult("SCORER", "R. Lewandowski",
                        new PredictionResultView.PlayerRef(7001L, "R. Lewandowski"), false,
                        PredictionOutcome.HIT, PredictionResult.WON, 1));
    }

    @Test
    void predictionResult_cancelledFixture_reportsVoidWithoutPoints() {
        when(fixturePort.fixtureOutcome(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureOutcome(LEAGUE, null, null, null, null)));
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndFixtureApiId(USER, FIXTURE)).thenReturn(List.of(voidedScorer()));
        when(fixturePort.playerNames(FIXTURE, Set.of(7001L))).thenReturn(Map.of(7001L, "R. Lewandowski"));

        PredictionResultView result = service().predictionResult(FIXTURE);

        assertThat(result.actualScore()).isEqualTo(new PredictionResultView.ActualScore(null, null, null, null));
        assertThat(result.totalGlobalPoints()).isZero();
        assertThat(result.bets()).containsExactly(
                new PredictionResultView.BetResult("SCORER", "R. Lewandowski",
                        new PredictionResultView.PlayerRef(7001L, "R. Lewandowski"), false,
                        PredictionOutcome.VOID, PredictionResult.VOID, 0));
    }

    @Test
    void predictionResult_unknownPlayer_fallsBackToApiId() {
        when(fixturePort.fixtureOutcome(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureOutcome(LEAGUE, 2, 1, null, null)));
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndFixtureApiId(USER, FIXTURE)).thenReturn(List.of(scoredScorer()));
        when(fixturePort.playerNames(FIXTURE, Set.of(7001L))).thenReturn(Map.of());

        PredictionResultView result = service().predictionResult(FIXTURE);

        assertThat(result.bets()).containsExactly(
                new PredictionResultView.BetResult("SCORER", "7001",
                        new PredictionResultView.PlayerRef(7001L, null), false,
                        PredictionOutcome.HIT, PredictionResult.WON, 1));
    }

    @Test
    void predictionResult_noScorerBet_isFlaggedWithoutAPlayer() {
        UserPrediction nobody = UserPrediction.nobody(USER, FIXTURE, BetType.SCORER);
        nobody.applyScoring(PredictionOutcome.HIT, PredictionResult.WON, 2, 2, SETTLED_AT);
        when(fixturePort.fixtureOutcome(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureOutcome(LEAGUE, 1, 0, null, null)));
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndFixtureApiId(USER, FIXTURE)).thenReturn(List.of(nobody));

        PredictionResultView result = service().predictionResult(FIXTURE);

        assertThat(result.bets()).containsExactly(
                new PredictionResultView.BetResult("SCORER", "NOBODY", null, true,
                        PredictionOutcome.HIT, PredictionResult.WON, 2));
    }

    @Test
    void predictionResult_unknownFixture_throwsNotFound() {
        when(fixturePort.fixtureOutcome(FIXTURE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().predictionResult(FIXTURE))
                .isInstanceOf(FixtureNotFoundException.class);
    }

    @Test
    void predictionResult_stillPending_throwsNotReady() {
        when(fixturePort.fixtureOutcome(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureOutcome(LEAGUE, null, null, null, null)));
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndFixtureApiId(USER, FIXTURE)).thenReturn(List.of(UserPrediction.exactScore(USER, FIXTURE, 2, 1)));

        assertThatThrownBy(() -> service().predictionResult(FIXTURE))
                .isInstanceOf(PredictionResultNotReadyException.class);
    }

    @Test
    void predictionResult_noPredictions_throwsNotReady() {
        when(fixturePort.fixtureOutcome(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureOutcome(LEAGUE, 2, 1, null, null)));
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(repository.findByUserIdAndFixtureApiId(USER, FIXTURE)).thenReturn(List.of());

        assertThatThrownBy(() -> service().predictionResult(FIXTURE))
                .isInstanceOf(PredictionResultNotReadyException.class);
    }
}
