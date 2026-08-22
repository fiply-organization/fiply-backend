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

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_tier", updatable = false)
    private RankTier previousTier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private RankTier tier;

    @Column(nullable = false, updatable = false)
    private int rating;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private OffsetDateTime changedAt;

    public static RankChange record(UUID userId, RankTier previousTier, RankTier tier, int rating,
                                    OffsetDateTime changedAt) {
        RankChange change = new RankChange();
        change.userId = userId;
        change.previousTier = previousTier;
        change.tier = tier;
        change.rating = rating;
        change.changedAt = changedAt;
        return change;
    }
}
