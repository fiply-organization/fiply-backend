package com.typer.football.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "fixture_statistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FixtureStatistic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fixture_id", nullable = false, updatable = false)
    private Fixture fixture;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    private Integer possession;

    @Column(name = "expected_goals")
    private BigDecimal expectedGoals;

    @Column(name = "shots_total")
    private Integer shotsTotal;

    @Column(name = "shots_on_goal")
    private Integer shotsOnGoal;

    @Column(name = "shots_off_goal")
    private Integer shotsOffGoal;

    @Column(name = "shots_blocked")
    private Integer shotsBlocked;

    @Column(name = "goalkeeper_saves")
    private Integer goalkeeperSaves;

    @Column(name = "corner_kicks")
    private Integer cornerKicks;

    private Integer fouls;

    private Integer offsides;

    @Column(name = "yellow_cards")
    private Integer yellowCards;

    @Column(name = "red_cards")
    private Integer redCards;

    @Column(name = "passes_total")
    private Integer passesTotal;

    @Column(name = "passes_accurate")
    private Integer passesAccurate;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    private FixtureStatistic(Fixture fixture, Team team) {
        this.fixture = fixture;
        this.team = team;
    }

    public static FixtureStatistic fromApi(Fixture fixture, Team team) {
        return new FixtureStatistic(fixture, team);
    }

    public void updateFromApi(Integer possession, BigDecimal expectedGoals,
                              Integer shotsTotal, Integer shotsOnGoal, Integer shotsOffGoal, Integer shotsBlocked,
                              Integer goalkeeperSaves, Integer cornerKicks, Integer fouls, Integer offsides,
                              Integer yellowCards, Integer redCards, Integer passesTotal, Integer passesAccurate) {
        this.possession = possession;
        this.expectedGoals = expectedGoals;
        this.shotsTotal = shotsTotal;
        this.shotsOnGoal = shotsOnGoal;
        this.shotsOffGoal = shotsOffGoal;
        this.shotsBlocked = shotsBlocked;
        this.goalkeeperSaves = goalkeeperSaves;
        this.cornerKicks = cornerKicks;
        this.fouls = fouls;
        this.offsides = offsides;
        this.yellowCards = yellowCards;
        this.redCards = redCards;
        this.passesTotal = passesTotal;
        this.passesAccurate = passesAccurate;
    }
}
