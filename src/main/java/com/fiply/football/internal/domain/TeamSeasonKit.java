package com.fiply.football.internal.domain;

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

@Entity
@Table(name = "team_season_kits")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeamSeasonKit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    @Column(name = "season_year", nullable = false, updatable = false)
    private Integer seasonYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "kit", nullable = false, updatable = false)
    private FixtureSide kit;

    @Column(name = "outfield_primary_color")
    private String outfieldPrimaryColor;

    @Column(name = "outfield_secondary_color")
    private String outfieldSecondaryColor;

    @Column(name = "outfield_number_color")
    private String outfieldNumberColor;

    @Column(name = "goalkeeper_primary_color")
    private String goalkeeperPrimaryColor;

    @Column(name = "goalkeeper_secondary_color")
    private String goalkeeperSecondaryColor;

    @Column(name = "goalkeeper_number_color")
    private String goalkeeperNumberColor;

    public KitColors outfieldKit() {
        return KitColors.fromStored(outfieldPrimaryColor, outfieldNumberColor, outfieldSecondaryColor);
    }

    public KitColors goalkeeperKit() {
        return KitColors.fromStored(goalkeeperPrimaryColor, goalkeeperNumberColor, goalkeeperSecondaryColor);
    }
}
