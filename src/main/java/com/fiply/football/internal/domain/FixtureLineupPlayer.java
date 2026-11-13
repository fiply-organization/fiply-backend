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

@Entity
@Table(name = "fixture_lineup_players")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FixtureLineupPlayer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lineup_id", nullable = false, updatable = false)
    private FixtureLineup lineup;

    @Column(name = "player_api_id")
    private Long playerApiId;

    @Column(name = "player_name")
    private String playerName;

    @Column(name = "shirt_number")
    private Integer shirtNumber;

    private String position;

    private String grid;

    @Column(nullable = false)
    private boolean starter;

    private FixtureLineupPlayer(FixtureLineup lineup, Long playerApiId, String playerName,
                                Integer shirtNumber, String position, String grid, boolean starter) {
        this.lineup = lineup;
        this.playerApiId = playerApiId;
        this.playerName = playerName;
        this.shirtNumber = shirtNumber;
        this.position = position;
        this.grid = grid;
        this.starter = starter;
    }

    public static FixtureLineupPlayer fromApi(FixtureLineup lineup, Long playerApiId, String playerName,
                                              Integer shirtNumber, String position, String grid, boolean starter) {
        return new FixtureLineupPlayer(lineup, playerApiId, playerName, shirtNumber, position, grid, starter);
    }

    public String playerPosition() {
        if (position == null) {
            return null;
        }
        return switch (position) {
            case "G" -> "Goalkeeper";
            case "D" -> "Defender";
            case "M" -> "Midfielder";
            case "F" -> "Attacker";
            default -> null;
        };
    }
}
