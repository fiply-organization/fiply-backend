package com.typer.ranks.internal.domain;

import com.typer.ranks.RankTier;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "player_ranks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerRank {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RankTier tier;

    @Column(nullable = false)
    private int rating;

    @Column(name = "settled_predictions", nullable = false)
    private int settledPredictions;

    @Column(name = "won_predictions", nullable = false)
    private int wonPredictions;

    @Column(name = "changed_at", nullable = false)
    private OffsetDateTime changedAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static PlayerRank first(UUID userId, RankTier tier, int rating, int settledPredictions,
                                   int wonPredictions, OffsetDateTime now) {
        PlayerRank rank = new PlayerRank();
        rank.userId = userId;
        rank.tier = tier;
        rank.rating = rating;
        rank.settledPredictions = settledPredictions;
        rank.wonPredictions = wonPredictions;
        rank.changedAt = now;
        rank.updatedAt = now;
        return rank;
    }

    public boolean isAt(RankTier candidate) {
        return tier == candidate;
    }

    public void update(RankTier tier, int rating, int settledPredictions, int wonPredictions, OffsetDateTime now) {
        if (this.tier != tier) {
            this.changedAt = now;
        }
        this.tier = tier;
        this.rating = rating;
        this.settledPredictions = settledPredictions;
        this.wonPredictions = wonPredictions;
        this.updatedAt = now;
    }
}
