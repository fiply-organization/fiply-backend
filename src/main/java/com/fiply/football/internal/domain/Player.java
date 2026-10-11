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
@Table(name = "players")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "api_id", nullable = false, updatable = false)
    private Long apiId;

    @Column(nullable = false)
    private String name;

    @Column(name = "search_name", insertable = false, updatable = false)
    private String searchName;

    private String position;

    @Column(name = "shirt_number")
    private Integer shirtNumber;

    private String photo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id")
    private Team team;

    private Player(Long apiId, String name, String position, Integer shirtNumber, String photo, Team team) {
        this.apiId = apiId;
        this.name = name;
        this.position = position;
        this.shirtNumber = shirtNumber;
        this.photo = photo;
        this.team = team;
    }

    public static Player fromApi(Long apiId, String name, String position, Integer shirtNumber, String photo, Team team) {
        return new Player(apiId, name, position, shirtNumber, photo, team);
    }

    public void updateFromApi(String name, String position, Integer shirtNumber, String photo, Team team) {
        this.name = name;
        this.position = position;
        this.shirtNumber = shirtNumber;
        this.photo = photo;
        this.team = team;
    }
}
