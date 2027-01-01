package com.fiply.achievements.internal.domain;

import com.fiply.achievements.internal.AchievementKey;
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
@Table(name = "player_achievement_levels")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerAchievementLevel {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "achievement_key", nullable = false, updatable = false)
    private AchievementKey key;

    @Column(nullable = false, updatable = false)
    private int level;

    @Column(name = "earned_at", nullable = false, updatable = false)
    private OffsetDateTime earnedAt;

    @Column(name = "seen_at")
    private OffsetDateTime seenAt;
}
