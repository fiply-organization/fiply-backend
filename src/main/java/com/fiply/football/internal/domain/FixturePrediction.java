package com.fiply.football.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.stream.Stream;

@Entity
@Table(name = "fixture_predictions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FixturePrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fixture_id", nullable = false, updatable = false)
    private Fixture fixture;

    @Column(name = "winner_team_api_id")
    private Long winnerTeamApiId;

    @Column(name = "percent_home")
    private Integer percentHome;

    @Column(name = "percent_draw")
    private Integer percentDraw;

    @Column(name = "percent_away")
    private Integer percentAway;

    private String advice;

    @Column(name = "form_home")
    private Integer formHome;

    @Column(name = "form_away")
    private Integer formAway;

    @Column(name = "attack_home")
    private Integer attackHome;

    @Column(name = "attack_away")
    private Integer attackAway;

    @Column(name = "defence_home")
    private Integer defenceHome;

    @Column(name = "defence_away")
    private Integer defenceAway;

    @Column(name = "poisson_home")
    private Integer poissonHome;

    @Column(name = "poisson_away")
    private Integer poissonAway;

    @Column(name = "h2h_home")
    private Integer h2hHome;

    @Column(name = "h2h_away")
    private Integer h2hAway;

    @Column(name = "goals_home")
    private Integer goalsHome;

    @Column(name = "goals_away")
    private Integer goalsAway;

    @Column(name = "total_home")
    private Integer totalHome;

    @Column(name = "total_away")
    private Integer totalAway;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "fetched_at", nullable = false)
    private OffsetDateTime fetchedAt;

    private FixturePrediction(Fixture fixture, OffsetDateTime fetchedAt) {
        this.fixture = fixture;
        this.fetchedAt = fetchedAt;
    }

    public static FixturePrediction fromApi(Fixture fixture, OffsetDateTime fetchedAt) {
        return new FixturePrediction(fixture, fetchedAt);
    }

    public boolean hasForecast() {
        return Stream.of(winnerTeamApiId, advice, percentHome, percentDraw, percentAway, formHome, formAway,
                        attackHome, attackAway, defenceHome, defenceAway, poissonHome, poissonAway, h2hHome, h2hAway,
                        goalsHome, goalsAway, totalHome, totalAway)
                .anyMatch(Objects::nonNull);
    }

    public void markFetched(OffsetDateTime fetchedAt) {
        this.fetchedAt = fetchedAt;
    }

    public void updateOutcome(Long winnerTeamApiId, String advice,
                              Integer percentHome, Integer percentDraw, Integer percentAway) {
        this.winnerTeamApiId = winnerTeamApiId;
        this.advice = advice;
        this.percentHome = percentHome;
        this.percentDraw = percentDraw;
        this.percentAway = percentAway;
    }

    public void updateComparison(Integer formHome, Integer formAway,
                                 Integer attackHome, Integer attackAway,
                                 Integer defenceHome, Integer defenceAway,
                                 Integer poissonHome, Integer poissonAway,
                                 Integer h2hHome, Integer h2hAway,
                                 Integer goalsHome, Integer goalsAway,
                                 Integer totalHome, Integer totalAway) {
        this.formHome = formHome;
        this.formAway = formAway;
        this.attackHome = attackHome;
        this.attackAway = attackAway;
        this.defenceHome = defenceHome;
        this.defenceAway = defenceAway;
        this.poissonHome = poissonHome;
        this.poissonAway = poissonAway;
        this.h2hHome = h2hHome;
        this.h2hAway = h2hAway;
        this.goalsHome = goalsHome;
        this.goalsAway = goalsAway;
        this.totalHome = totalHome;
        this.totalAway = totalAway;
    }
}
