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
@Table(name = "rank_changes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String sport;

    @Column(name = "season_key", nullable = false, updatable = false)
    private String seasonKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_tier", updatable = false)
    private RankTier previousTier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private RankTier tier;

    @Column(nullable = false, updatable = false)
    private double bar;

    @Column(name = "bet_id", nullable = false, updatable = false)
    private UUID betId;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private OffsetDateTime changedAt;

    public static RankChange record(UUID userId, String sport, String seasonKey, RankTier previousTier,
                                    RankTier tier, double bar, UUID betId, OffsetDateTime changedAt) {
        RankChange change = new RankChange();
        change.userId = userId;
        change.sport = sport;
        change.seasonKey = seasonKey;
        change.previousTier = previousTier;
        change.tier = tier;
        change.bar = bar;
        change.betId = betId;
        change.changedAt = changedAt;
        return change;
    }

    public boolean sameAs(RankChange other) {
        return previousTier == other.previousTier && tier == other.tier && Double.compare(bar, other.bar) == 0
                && betId.equals(other.betId) && changedAt.isEqual(other.changedAt);
    }
}
