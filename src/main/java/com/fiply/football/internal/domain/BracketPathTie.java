package com.fiply.football.internal.domain;

import com.fiply.football.KnockoutRound;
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
@Table(name = "bracket_paths")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BracketPathTie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "season_id", nullable = false, updatable = false)
    private Season season;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private KnockoutRound round;

    @Column(nullable = false, updatable = false)
    private Integer position;

    @Column(name = "first_team_api_id", nullable = false, updatable = false)
    private Long firstTeamApiId;

    @Column(name = "second_team_api_id", nullable = false, updatable = false)
    private Long secondTeamApiId;

    public static BracketPathTie of(Season season, KnockoutRound round, int position, long firstTeamApiId,
                                    long secondTeamApiId) {
        BracketPathTie tie = new BracketPathTie();
        tie.season = season;
        tie.round = round;
        tie.position = position;
        tie.firstTeamApiId = firstTeamApiId;
        tie.secondTeamApiId = secondTeamApiId;
        return tie;
    }
}
