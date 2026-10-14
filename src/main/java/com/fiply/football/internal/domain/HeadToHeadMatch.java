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

import java.time.OffsetDateTime;

@Entity
@Table(name = "head_to_head_matches")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HeadToHeadMatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pair_id", nullable = false, updatable = false)
    private HeadToHeadPair pair;

    @Column(name = "fixture_api_id", nullable = false, updatable = false)
    private Long fixtureApiId;

    @Column(name = "kickoff_at", nullable = false, updatable = false)
    private OffsetDateTime kickoffAt;

    @Column(name = "league_api_id", nullable = false, updatable = false)
    private Long leagueApiId;

    @Column(name = "league_name", nullable = false, updatable = false)
    private String leagueName;

    @Column(name = "league_logo", updatable = false)
    private String leagueLogo;

    @Column(name = "home_team_api_id", nullable = false, updatable = false)
    private Long homeTeamApiId;

    @Column(name = "away_team_api_id", nullable = false, updatable = false)
    private Long awayTeamApiId;

    @Column(name = "goals_home", updatable = false)
    private Integer goalsHome;

    @Column(name = "goals_away", updatable = false)
    private Integer goalsAway;

    public static HeadToHeadMatch of(HeadToHeadPair pair, long fixtureApiId, OffsetDateTime kickoffAt,
                                     long leagueApiId, String leagueName, String leagueLogo,
                                     long homeTeamApiId, long awayTeamApiId, Integer goalsHome, Integer goalsAway) {
        HeadToHeadMatch match = new HeadToHeadMatch();
        match.pair = pair;
        match.fixtureApiId = fixtureApiId;
        match.kickoffAt = kickoffAt;
        match.leagueApiId = leagueApiId;
        match.leagueName = leagueName;
        match.leagueLogo = leagueLogo;
        match.homeTeamApiId = homeTeamApiId;
        match.awayTeamApiId = awayTeamApiId;
        match.goalsHome = goalsHome;
        match.goalsAway = goalsAway;
        return match;
    }
}
