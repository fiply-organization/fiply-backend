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
@Table(name = "season_team_results")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SeasonTeamResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "season_id", nullable = false, updatable = false)
    private Season season;

    @Column(name = "team_api_id", nullable = false, updatable = false)
    private Long teamApiId;

    @Column(nullable = false)
    private String stage;

    @Column(name = "stage_label")
    private String stageLabel;

    @Column(name = "final_place")
    private Integer finalPlace;

    public static SeasonTeamResult of(Season season, long teamApiId, String stage, String stageLabel,
                                      Integer finalPlace) {
        SeasonTeamResult result = new SeasonTeamResult();
        result.season = season;
        result.teamApiId = teamApiId;
        result.stage = stage;
        result.stageLabel = stageLabel;
        result.finalPlace = finalPlace;
        return result;
    }
}
