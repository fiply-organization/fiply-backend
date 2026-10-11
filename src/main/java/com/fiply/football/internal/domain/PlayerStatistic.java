package com.fiply.football.internal.domain;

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

    private Integer appearances;

    private Integer lineups;

    private Integer minutes;

    private String position;

    private Integer goals;

    private Integer assists;

    @Column(name = "goals_conceded")
    private Integer goalsConceded;

    private Integer saves;

    @Column(name = "clean_sheets", nullable = false)
    private int cleanSheets;

    @Column(name = "yellow_cards")
    private Integer yellowCards;

    @Column(name = "red_cards")
    private Integer redCards;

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

    public void updateFromApi(Integer appearances, Integer lineups, Integer minutes, String position,
                              Integer goals, Integer assists, Integer goalsConceded, Integer saves,
                              Integer yellowCards, Integer redCards) {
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
