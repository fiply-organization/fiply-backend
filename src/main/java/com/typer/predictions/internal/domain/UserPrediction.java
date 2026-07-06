package com.typer.predictions.internal.domain;

import com.typer.shared.game.BetType;
import com.typer.shared.game.CardsBucket;
import com.typer.shared.game.PredictionOutcome;
import com.typer.shared.game.PredictionScope;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "user_predictions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserPrediction {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PredictionScope scope;

    @Column(name = "fixture_api_id", updatable = false)
    private Long fixtureApiId;

    @Column(name = "season_api_id", updatable = false)
    private Long seasonApiId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private BetType type;

    @Column(name = "predicted_home_goals")
    private Integer predictedHomeGoals;

    @Column(name = "predicted_away_goals")
    private Integer predictedAwayGoals;

    @Column(name = "predicted_player_api_id")
    private Long predictedPlayerApiId;

    @Enumerated(EnumType.STRING)
    @Column(name = "predicted_cards_bucket")
    private CardsBucket predictedCardsBucket;

    @Column(name = "odd_snapshot", precision = 10, scale = 3)
    private BigDecimal oddSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PredictionResult result;

    @Enumerated(EnumType.STRING)
    private PredictionOutcome outcome;

    @Column(name = "global_points", nullable = false)
    private int globalPoints;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    private static UserPrediction matchBet(UUID userId, long fixtureApiId, BetType type) {
        UserPrediction prediction = new UserPrediction();
        prediction.id = UUID.randomUUID();
        prediction.userId = userId;
        prediction.scope = PredictionScope.MATCH;
        prediction.fixtureApiId = fixtureApiId;
        prediction.type = type;
        prediction.result = PredictionResult.PENDING;
        prediction.globalPoints = 0;
        return prediction;
    }

    public static UserPrediction exactScore(UUID userId, long fixtureApiId, int homeGoals, int awayGoals) {
        UserPrediction prediction = matchBet(userId, fixtureApiId, BetType.EXACT_SCORE);
        prediction.predictedHomeGoals = homeGoals;
        prediction.predictedAwayGoals = awayGoals;
        return prediction;
    }

    public static UserPrediction scorer(UUID userId, long fixtureApiId, long playerApiId) {
        UserPrediction prediction = matchBet(userId, fixtureApiId, BetType.SCORER);
        prediction.predictedPlayerApiId = playerApiId;
        return prediction;
    }

    public static UserPrediction assist(UUID userId, long fixtureApiId, long playerApiId) {
        UserPrediction prediction = matchBet(userId, fixtureApiId, BetType.ASSIST);
        prediction.predictedPlayerApiId = playerApiId;
        return prediction;
    }

    public static UserPrediction cards(UUID userId, long fixtureApiId, CardsBucket cardsBucket) {
        UserPrediction prediction = matchBet(userId, fixtureApiId, BetType.CARDS);
        prediction.predictedCardsBucket = cardsBucket;
        return prediction;
    }

    public void updateScore(int homeGoals, int awayGoals) {
        this.predictedHomeGoals = homeGoals;
        this.predictedAwayGoals = awayGoals;
    }

    public void updatePlayer(long playerApiId) {
        this.predictedPlayerApiId = playerApiId;
    }

    public void updateCards(CardsBucket cardsBucket) {
        this.predictedCardsBucket = cardsBucket;
    }

    public void applyScoring(PredictionOutcome outcome, PredictionResult result, int globalPoints) {
        this.outcome = outcome;
        this.result = result;
        this.globalPoints = globalPoints;
    }
}
