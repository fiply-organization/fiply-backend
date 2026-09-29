package com.typer.ranks.internal.domain;

import com.typer.ranks.RankTier;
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

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "rank_days")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String sport;

    @Column(name = "season_key", nullable = false, updatable = false)
    private String seasonKey;

    @Column(nullable = false, updatable = false)
    private LocalDate day;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private RankTier tier;

    @Column(name = "tier_index", nullable = false, updatable = false)
    private int tierIndex;

    @Column(nullable = false, updatable = false)
    private double bar;

    @Column(name = "settled_count", nullable = false, updatable = false)
    private int settledCount;

    @Column(updatable = false)
    private Double accuracy;

    public static RankDay of(UUID userId, String sport, String seasonKey, LocalDate day, RankTier tier, int tierIndex, double bar,
                             int settledCount, Double accuracy) {
        RankDay rankDay = new RankDay();
        rankDay.userId = userId;
        rankDay.sport = sport;
        rankDay.seasonKey = seasonKey;
        rankDay.day = day;
        rankDay.tier = tier;
        rankDay.tierIndex = tierIndex;
        rankDay.bar = bar;
        rankDay.settledCount = settledCount;
        rankDay.accuracy = accuracy;
        return rankDay;
    }
}
