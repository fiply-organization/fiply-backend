package com.fiply.ranks.internal.domain;

import com.fiply.ranks.RankTier;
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
import java.util.UUID;

@Entity
@Table(name = "player_rank_seasons")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerRankSeason {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String sport;

    @Column(name = "season_key", nullable = false, updatable = false)
    private String seasonKey;

    @Column(name = "settled_count", nullable = false)
    private int settledCount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RankTier tier;

    @Column(name = "tier_index", nullable = false)
    private int tierIndex;

    @Column(nullable = false)
    private double bar;

    @Column(name = "elite_points")
    private Double elitePoints;

    @Column(name = "shield_left", nullable = false)
    private int shieldLeft;

    @Column(name = "bets_since_placement", nullable = false)
    private int betsSincePlacement;

    private Double accuracy;

    @Column(name = "form_z")
    private Double formZ;

    @Enumerated(EnumType.STRING)
    @Column(name = "peak_tier")
    private RankTier peakTier;

    @Column(name = "changed_at")
    private OffsetDateTime changedAt;

    @Column(name = "last_settled_at")
    private OffsetDateTime lastSettledAt;

    @Column(name = "last_bet_id")
    private UUID lastBetId;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static PlayerRankSeason of(UUID userId, String sport, String seasonKey) {
        PlayerRankSeason season = new PlayerRankSeason();
        season.userId = userId;
        season.sport = sport;
        season.seasonKey = seasonKey;
        season.tier = RankTier.UNRANKED;
        season.tierIndex = -1;
        return season;
    }

    public void apply(Snapshot snapshot, OffsetDateTime now) {
        this.settledCount = snapshot.settledCount();
        this.tier = snapshot.tier();
        this.tierIndex = snapshot.tierIndex();
        this.bar = snapshot.bar();
        this.elitePoints = snapshot.elitePoints();
        this.shieldLeft = snapshot.shieldLeft();
        this.betsSincePlacement = snapshot.betsSincePlacement();
        this.accuracy = snapshot.accuracy();
        this.formZ = snapshot.formZ();
        this.peakTier = snapshot.peakTier();
        this.changedAt = snapshot.changedAt();
        this.lastSettledAt = snapshot.lastSettledAt();
        this.lastBetId = snapshot.lastBetId();
        this.updatedAt = now;
    }

    public record Snapshot(int settledCount, RankTier tier, int tierIndex, double bar, Double elitePoints,
                           int shieldLeft, int betsSincePlacement, Double accuracy, Double formZ, RankTier peakTier,
                           OffsetDateTime changedAt, OffsetDateTime lastSettledAt, UUID lastBetId) {
    }
}
