package com.fiply.notifications.internal.domain;

import com.fiply.notifications.PushCategory;
import com.fiply.notifications.internal.PushSwitches;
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

    @Column(nullable = false)
    private boolean groups;

    @Column(name = "group_invites", nullable = false)
    private boolean groupInvites;

    @Column(name = "match_lineups", nullable = false)
    private boolean matchLineups;

    @Column(nullable = false)
    private boolean ranks;

    @Column(nullable = false)
    private boolean badges;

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
        this.groups = switches.groups();
        if (switches.groupInvites() != null) {
            this.groupInvites = switches.groupInvites();
        }
        if (switches.matchLineups() != null) {
            this.matchLineups = switches.matchLineups();
        }
        if (switches.ranks() != null) {
            this.ranks = switches.ranks();
        }
        if (switches.badges() != null) {
            this.badges = switches.badges();
        }
        this.updatedAt = now;
    }

    public boolean allows(PushCategory category) {
        return switch (category) {
            case MATCH_START -> matchStart;
            case MATCH_GOAL -> matchGoals;
            case MATCH_RESULT -> matchResults;
            case FRIENDS -> friends;
            case GROUP_JOINED -> groups;
            case GROUP_INVITED, NO_GROUP -> groupInvites;
            case MATCH_LINEUPS -> matchLineups;
            case RANKS -> ranks;
            case BADGES -> badges;
            case ANNOUNCEMENT -> true;
        };
    }
}
