package com.fiply.ranks.internal.domain;

import com.fiply.ranks.RankTier;
import com.fiply.ranks.internal.RankEventType;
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
@Table(name = "rank_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RankEvent {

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
    @Column(nullable = false, updatable = false)
    private RankEventType kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_tier")
    private RankTier previousTier;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RankTier tier;

    @Column(name = "previous_progress")
    private Integer previousProgress;

    private Integer progress;

    @Column(name = "occurred_at", nullable = false)
    private OffsetDateTime occurredAt;

    @Column(name = "seen_at")
    private OffsetDateTime seenAt;

    public static RankEvent of(UUID userId, String sport, String seasonKey, RankEventType kind, RankTier previousTier,
                               RankTier tier, Integer previousProgress, Integer progress,
                               OffsetDateTime occurredAt) {
        RankEvent event = new RankEvent();
        event.userId = userId;
        event.sport = sport;
        event.seasonKey = seasonKey;
        event.kind = kind;
        event.previousTier = previousTier;
        event.tier = tier;
        event.previousProgress = previousProgress;
        event.progress = progress;
        event.occurredAt = occurredAt;
        return event;
    }

    public void follow(RankEvent replayed) {
        this.previousTier = replayed.previousTier;
        this.tier = replayed.tier;
        this.previousProgress = replayed.previousProgress;
        this.progress = replayed.progress;
        this.occurredAt = replayed.occurredAt;
    }

    public void markSeen(OffsetDateTime now) {
        if (seenAt == null) {
            seenAt = now;
        }
    }
}
