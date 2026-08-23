package com.typer.predictions.internal.domain;

import com.typer.shared.game.SeasonMarketType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "season_market_results")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SeasonMarketResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "league_api_id", nullable = false, updatable = false)
    private long leagueApiId;

    @Column(name = "season_year", nullable = false, updatable = false)
    private int seasonYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "market_type", nullable = false, updatable = false)
    private SeasonMarketType marketType;

    @Column(name = "winning_team_api_id")
    private Long winningTeamApiId;

    @Column(name = "winning_player_api_id")
    private Long winningPlayerApiId;

    @Column(name = "resolved_at", nullable = false)
    private OffsetDateTime resolvedAt;

    public static SeasonMarketResult team(long leagueApiId, int seasonYear, SeasonMarketType marketType,
                                          long teamApiId, OffsetDateTime resolvedAt) {
        SeasonMarketResult result = base(leagueApiId, seasonYear, marketType, resolvedAt);
        result.winningTeamApiId = teamApiId;
        return result;
    }

    public static SeasonMarketResult player(long leagueApiId, int seasonYear, SeasonMarketType marketType,
                                            long playerApiId, OffsetDateTime resolvedAt) {
        SeasonMarketResult result = base(leagueApiId, seasonYear, marketType, resolvedAt);
        result.winningPlayerApiId = playerApiId;
        return result;
    }

    private static SeasonMarketResult base(long leagueApiId, int seasonYear, SeasonMarketType marketType,
                                           OffsetDateTime resolvedAt) {
        SeasonMarketResult result = new SeasonMarketResult();
        result.leagueApiId = leagueApiId;
        result.seasonYear = seasonYear;
        result.marketType = marketType;
        result.resolvedAt = resolvedAt;
        return result;
    }

    public boolean hasWinner(long candidateApiId) {
        Long winner = winningTeamApiId != null ? winningTeamApiId : winningPlayerApiId;
        return winner != null && winner == candidateApiId;
    }

    public void reresolve(Long teamApiId, Long playerApiId, OffsetDateTime resolvedAt) {
        this.winningTeamApiId = teamApiId;
        this.winningPlayerApiId = playerApiId;
        this.resolvedAt = resolvedAt;
    }
}
