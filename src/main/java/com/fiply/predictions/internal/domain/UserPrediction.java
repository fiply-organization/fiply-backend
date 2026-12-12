package com.fiply.predictions.internal.domain;

import com.fiply.shared.game.BetType;
import com.fiply.shared.game.CardsBucket;
import com.fiply.shared.game.PredictionOutcome;
import com.fiply.shared.game.PredictionScope;
import com.fiply.shared.game.SeasonMarketType;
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
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@DynamicUpdate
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

    @Column(name = "fixture_league_api_id", updatable = false)
    private Long fixtureLeagueApiId;

    @Column(name = "fixture_season_year", updatable = false)
    private Integer fixtureSeasonYear;

    @Column(name = "kickoff_at")
    private OffsetDateTime kickoffAt;

    @Column(name = "league_api_id", updatable = false)
    private Long leagueApiId;

    @Column(name = "season_year", updatable = false)
    private Integer seasonYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "bet_type", updatable = false)
    private BetType betType;

    @Enumerated(EnumType.STRING)
    @Column(name = "market_type", updatable = false)
    private SeasonMarketType marketType;

    @Column(name = "predicted_home_goals")
    private Integer predictedHomeGoals;

    @Column(name = "predicted_away_goals")
    private Integer predictedAwayGoals;

    @Column(name = "predicted_player_api_id")
    private Long predictedPlayerApiId;

    @Column(name = "predicted_team_api_id")
    private Long predictedTeamApiId;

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

    @Column(name = "max_points", nullable = false)
    private int maxPoints;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "settled_at")
    private OffsetDateTime settledAt;

    @Column(name = "held_at")
    private OffsetDateTime heldAt;

    private static UserPrediction matchBet(UUID userId, long fixtureApiId, BetType type) {
        UserPrediction prediction = new UserPrediction();
        prediction.id = UUID.randomUUID();
        prediction.userId = userId;
        prediction.scope = PredictionScope.MATCH;
        prediction.fixtureApiId = fixtureApiId;
        prediction.betType = type;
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

    public static UserPrediction nobody(UUID userId, long fixtureApiId, BetType type) {
        if (type != BetType.SCORER && type != BetType.ASSIST) {
            throw new IllegalArgumentException("Only scorer and assist bets can pick nobody, not " + type);
        }
        return matchBet(userId, fixtureApiId, type);
    }

    public static UserPrediction cards(UUID userId, long fixtureApiId, CardsBucket cardsBucket) {
        UserPrediction prediction = matchBet(userId, fixtureApiId, BetType.CARDS);
        prediction.predictedCardsBucket = cardsBucket;
        return prediction;
    }

    private static UserPrediction seasonPick(UUID userId, long leagueApiId, int seasonYear, SeasonMarketType type) {
        UserPrediction prediction = new UserPrediction();
        prediction.id = UUID.randomUUID();
        prediction.userId = userId;
        prediction.scope = PredictionScope.SEASON;
        prediction.leagueApiId = leagueApiId;
        prediction.seasonYear = seasonYear;
        prediction.marketType = type;
        prediction.result = PredictionResult.PENDING;
        prediction.globalPoints = 0;
        return prediction;
    }

    public static UserPrediction seasonTeamPick(UUID userId, long leagueApiId, int seasonYear,
                                                SeasonMarketType type, long teamApiId) {
        UserPrediction prediction = seasonPick(userId, leagueApiId, seasonYear, type);
        prediction.predictedTeamApiId = teamApiId;
        return prediction;
    }

    public static UserPrediction seasonPlayerPick(UUID userId, long leagueApiId, int seasonYear,
                                                  SeasonMarketType type, long playerApiId) {
        UserPrediction prediction = seasonPick(userId, leagueApiId, seasonYear, type);
        prediction.predictedPlayerApiId = playerApiId;
        return prediction;
    }

    public UserPrediction inCompetition(long leagueApiId, int seasonYear) {
        this.fixtureLeagueApiId = leagueApiId;
        this.fixtureSeasonYear = seasonYear;
        return this;
    }

    public UserPrediction kickingOffAt(OffsetDateTime kickoffAt) {
        this.kickoffAt = kickoffAt;
        return this;
    }

    public void updateTeam(long teamApiId) {
        this.predictedTeamApiId = teamApiId;
    }

    public void updateScore(int homeGoals, int awayGoals) {
        this.predictedHomeGoals = homeGoals;
        this.predictedAwayGoals = awayGoals;
    }

    public void updatePlayer(long playerApiId) {
        this.predictedPlayerApiId = playerApiId;
    }

    public void pickNobody() {
        this.predictedPlayerApiId = null;
    }

    public boolean picksNobody() {
        return (betType == BetType.SCORER || betType == BetType.ASSIST) && predictedPlayerApiId == null;
    }

    public void updateCards(CardsBucket cardsBucket) {
        this.predictedCardsBucket = cardsBucket;
    }

    public boolean isHeld() {
        return heldAt != null;
    }

    public void applyScoring(PredictionOutcome outcome, PredictionResult result, int globalPoints, int maxPoints,
                             OffsetDateTime settledAt) {
        this.outcome = outcome;
        this.result = result;
        this.globalPoints = globalPoints;
        this.maxPoints = maxPoints;
        if (this.settledAt == null && result != PredictionResult.PENDING) {
            this.settledAt = settledAt;
        }
    }
}
