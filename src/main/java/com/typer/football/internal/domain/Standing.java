package com.typer.football.internal.domain;

import com.typer.football.QualificationZone;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

import java.time.OffsetDateTime;

@Entity
@Table(name = "standings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Standing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "season_id", nullable = false, updatable = false)
    private Season season;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    @Column(name = "rank", nullable = false)
    private int rank;

    @Column(name = "group_label")
    private String groupLabel;

    @Column(nullable = false)
    private int played;

    @Column(nullable = false)
    private int win;

    @Column(nullable = false)
    private int draw;

    @Column(nullable = false)
    private int lose;

    @Column(name = "goals_for", nullable = false)
    private int goalsFor;

    @Column(name = "goals_against", nullable = false)
    private int goalsAgainst;

    @Column(name = "goals_diff", nullable = false)
    private int goalsDiff;

    @Column(nullable = false)
    private int points;

    private String form;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QualificationZone zone;

    private String description;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    private Standing(Season season, Team team) {
        this.season = season;
        this.team = team;
    }

    public static Standing fromApi(Season season, Team team) {
        return new Standing(season, team);
    }

    public void updateFromApi(int rank, String groupLabel, int played, int win, int draw, int lose,
                              int goalsFor, int goalsAgainst, int goalsDiff, int points,
                              String form, QualificationZone zone, String description) {
        this.rank = rank;
        this.groupLabel = groupLabel;
        this.played = played;
        this.win = win;
        this.draw = draw;
        this.lose = lose;
        this.goalsFor = goalsFor;
        this.goalsAgainst = goalsAgainst;
        this.goalsDiff = goalsDiff;
        this.points = points;
        this.form = form;
        this.zone = zone;
        this.description = description;
    }
}
