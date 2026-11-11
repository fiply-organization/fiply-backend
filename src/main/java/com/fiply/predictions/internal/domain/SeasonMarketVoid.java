package com.fiply.predictions.internal.domain;

import com.fiply.shared.game.SeasonMarketType;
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
@Table(name = "season_market_voids")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SeasonMarketVoid {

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

    @Column(name = "voided_at", nullable = false, updatable = false)
    private OffsetDateTime voidedAt;

    public static SeasonMarketVoid of(long leagueApiId, int seasonYear, SeasonMarketType marketType,
                                      OffsetDateTime voidedAt) {
        SeasonMarketVoid marker = new SeasonMarketVoid();
        marker.leagueApiId = leagueApiId;
        marker.seasonYear = seasonYear;
        marker.marketType = marketType;
        marker.voidedAt = voidedAt;
        return marker;
    }
}
