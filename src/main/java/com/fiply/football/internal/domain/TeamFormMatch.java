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
@Table(name = "team_form_matches")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeamFormMatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sync_id", nullable = false, updatable = false)
    private TeamFormSync sync;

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

    @Column(name = "home_team_name", nullable = false, updatable = false)
    private String homeTeamName;

    @Column(name = "home_team_logo", updatable = false)
    private String homeTeamLogo;

    @Column(name = "away_team_api_id", nullable = false, updatable = false)
    private Long awayTeamApiId;

    @Column(name = "away_team_name", nullable = false, updatable = false)
    private String awayTeamName;

    @Column(name = "away_team_logo", updatable = false)
    private String awayTeamLogo;

    @Column(name = "goals_home", updatable = false)
    private Integer goalsHome;

    @Column(name = "goals_away", updatable = false)
    private Integer goalsAway;

    public static TeamFormMatch of(TeamFormSync sync, long fixtureApiId, OffsetDateTime kickoffAt,
                                   long leagueApiId, String leagueName, String leagueLogo,
                                   ProviderTeam home, ProviderTeam away, Integer goalsHome, Integer goalsAway) {
        TeamFormMatch match = new TeamFormMatch();
        match.sync = sync;
        match.fixtureApiId = fixtureApiId;
        match.kickoffAt = kickoffAt;
        match.leagueApiId = leagueApiId;
        match.leagueName = leagueName;
        match.leagueLogo = leagueLogo;
        match.homeTeamApiId = home.apiId();
        match.homeTeamName = home.name();
        match.homeTeamLogo = home.logo();
        match.awayTeamApiId = away.apiId();
        match.awayTeamName = away.name();
        match.awayTeamLogo = away.logo();
        match.goalsHome = goalsHome;
        match.goalsAway = goalsAway;
        return match;
    }

    public ProviderTeam home() {
        return new ProviderTeam(homeTeamApiId, homeTeamName, homeTeamLogo);
    }

    public ProviderTeam away() {
        return new ProviderTeam(awayTeamApiId, awayTeamName, awayTeamLogo);
    }

    public record ProviderTeam(long apiId, String name, String logo) {
    }
}
