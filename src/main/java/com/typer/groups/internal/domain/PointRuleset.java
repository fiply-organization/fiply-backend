package com.typer.groups.internal.domain;

import com.typer.groups.RulesetPoints;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "point_rulesets")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointRuleset {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Column(name = "is_default", nullable = false)
    private boolean isDefault;

    @Column(name = "exact_score_points", nullable = false)
    private int exactScorePoints;

    @Column(name = "winner_points", nullable = false)
    private int winnerPoints;

    @Column(name = "scorer_points", nullable = false)
    private int scorerPoints;

    @Column(name = "assist_points", nullable = false)
    private int assistPoints;

    @Column(name = "cards_points", nullable = false)
    private int cardsPoints;

    @Column(name = "season_market_points", nullable = false)
    private int seasonMarketPoints;

    @Column(name = "odd_multiplier", precision = 10, scale = 2)
    private BigDecimal oddMultiplier;

    @Column(name = "odds_bookmaker_api_id")
    private Long oddsBookmakerApiId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public static PointRuleset custom(String name, RulesetValues values, OffsetDateTime createdAt) {
        PointRuleset ruleset = new PointRuleset();
        ruleset.id = UUID.randomUUID();
        ruleset.isDefault = false;
        ruleset.createdAt = createdAt;
        ruleset.apply(name, values);
        return ruleset;
    }

    public void apply(String name, RulesetValues values) {
        this.name = name;
        this.exactScorePoints = values.exactScore();
        this.winnerPoints = values.winner();
        this.scorerPoints = values.scorer();
        this.assistPoints = values.assist();
        this.cardsPoints = values.cards();
        this.seasonMarketPoints = values.seasonMarket();
    }

    public RulesetPoints points() {
        return new RulesetPoints(exactScorePoints, winnerPoints, scorerPoints, assistPoints,
                cardsPoints, seasonMarketPoints, oddMultiplier);
    }
}
