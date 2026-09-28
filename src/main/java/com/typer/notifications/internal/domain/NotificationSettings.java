package com.typer.notifications.internal.domain;

import com.typer.notifications.PushCategory;
import com.typer.notifications.internal.PushSwitches;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "notification_settings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationSettings {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "match_start", nullable = false)
    private boolean matchStart;

    @Column(name = "match_goals", nullable = false)
    private boolean matchGoals;

    @Column(name = "match_results", nullable = false)
    private boolean matchResults;

    @Column(nullable = false)
    private boolean friends;

    @Column(name = "achievements", nullable = false)
    private boolean achievements;

    @Column(nullable = false)
    private boolean muted;

    @Column(name = "muted_until")
    private OffsetDateTime mutedUntil;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static NotificationSettings defaultsFor(UUID userId, OffsetDateTime now) {
        NotificationSettings settings = new NotificationSettings();
        settings.userId = userId;
        settings.change(PushSwitches.allOn(), now);
        return settings;
    }

    public void change(PushSwitches switches, OffsetDateTime now) {
        this.matchStart = switches.matchStart();
        this.matchGoals = switches.matchGoals();
        this.matchResults = switches.matchResults();
        this.friends = switches.friends();
        this.achievements = switches.achievements();
        this.updatedAt = now;
    }

    public void mute(OffsetDateTime until, OffsetDateTime now) {
        this.muted = true;
        this.mutedUntil = until;
        this.updatedAt = now;
    }

    public void unmute(OffsetDateTime now) {
        this.muted = false;
        this.mutedUntil = null;
        this.updatedAt = now;
    }

    public boolean isMutedAt(OffsetDateTime now) {
        return muted && (mutedUntil == null || mutedUntil.isAfter(now));
    }

    public OffsetDateTime mutedUntilAt(OffsetDateTime now) {
        return isMutedAt(now) ? mutedUntil : null;
    }

    public boolean allows(PushCategory category, OffsetDateTime now) {
        if (isMutedAt(now)) {
            return false;
        }
        return switch (category) {
            case MATCH_START -> matchStart;
            case MATCH_GOAL -> matchGoals;
            case MATCH_RESULT -> matchResults;
            case FRIENDS -> friends;
            case ACHIEVEMENT_UNLOCKED -> achievements;
        };
    }
}
