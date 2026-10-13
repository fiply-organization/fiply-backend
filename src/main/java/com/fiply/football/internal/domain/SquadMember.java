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
@Table(name = "squad_members")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SquadMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "player_id", nullable = false, updatable = false)
    private Player player;

    @Column(name = "shirt_number")
    private Integer shirtNumber;

    private SquadMember(Team team, Player player, Integer shirtNumber) {
        this.team = team;
        this.player = player;
        this.shirtNumber = shirtNumber;
    }

    public static SquadMember of(Team team, Player player, Integer shirtNumber) {
        return new SquadMember(team, player, shirtNumber);
    }

    public void renumber(Integer shirtNumber) {
        this.shirtNumber = shirtNumber;
    }
}
