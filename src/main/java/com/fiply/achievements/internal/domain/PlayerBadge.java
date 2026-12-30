package com.fiply.achievements.internal.domain;

import com.fiply.achievements.internal.BadgeChallengeType;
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
@Table(name = "player_badges")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlayerBadge {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String sport;

    @Column(name = "badge_key", nullable = false, updatable = false)
    private String badgeKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "challenge_type", nullable = false, updatable = false)
    private BadgeChallengeType challengeType;

    @Column(nullable = false, updatable = false)
    private int target;

    @Column(name = "earned_at", nullable = false, updatable = false)
    private OffsetDateTime earnedAt;

    @Column(name = "seen_at")
    private OffsetDateTime seenAt;
}
