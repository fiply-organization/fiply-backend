package com.typer.notifications.internal.domain;

import com.typer.notifications.PushCategory;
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

    @Column(name = "match_goals", nullable = false)
    private boolean matchGoals;

    @Column(name = "match_results", nullable = false)
    private boolean matchResults;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static NotificationSettings defaultsFor(UUID userId, OffsetDateTime now) {
        NotificationSettings settings = new NotificationSettings();
        settings.userId = userId;
        settings.matchGoals = true;
        settings.matchResults = true;
        settings.updatedAt = now;
        return settings;
    }

    public void change(boolean matchGoals, boolean matchResults, OffsetDateTime now) {
        this.matchGoals = matchGoals;
        this.matchResults = matchResults;
        this.updatedAt = now;
    }

    public boolean allows(PushCategory category) {
        return switch (category) {
            case MATCH_GOAL -> matchGoals;
            case MATCH_RESULT -> matchResults;
        };
    }
}
