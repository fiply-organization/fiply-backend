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

import java.time.OffsetDateTime;

@Entity
@Table(name = "player_statistics")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerStatistic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "season_id", nullable = false, updatable = false)
    private Season season;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false, updatable = false)
    private Player player;

    @Column(nullable = false)
    private int appearances;

    @Column(nullable = false)
    private int lineups;

    @Column(nullable = false)
    private int minutes;

    private String position;

    @Column(nullable = false)
    private int goals;

    @Column(nullable = false)
    private int assists;

    @Column(name = "goals_conceded", nullable = false)
    private int goalsConceded;

    @Column(nullable = false)
    private int saves;

    @Column(name = "clean_sheets", nullable = false)
    private int cleanSheets;

    @Column(name = "yellow_cards", nullable = false)
    private int yellowCards;

    @Column(name = "red_cards", nullable = false)
    private int redCards;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    private PlayerStatistic(Season season, Team team, Player player) {
        this.season = season;
        this.team = team;
        this.player = player;
    }

    public static PlayerStatistic fromApi(Season season, Team team, Player player) {
        return new PlayerStatistic(season, team, player);
    }

    public void applyCleanSheets(int cleanSheets) {
        this.cleanSheets = cleanSheets;
    }

    public void updateFromApi(int appearances, int lineups, int minutes, String position,
                              int goals, int assists, int goalsConceded, int saves,
                              int yellowCards, int redCards) {
        this.appearances = appearances;
        this.lineups = lineups;
        this.minutes = minutes;
        this.position = position;
        this.goals = goals;
        this.assists = assists;
        this.goalsConceded = goalsConceded;
        this.saves = saves;
        this.yellowCards = yellowCards;
        this.redCards = redCards;
    }
}
