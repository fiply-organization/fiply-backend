package com.fiply.ranks.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rank.announcements")
public record RankAnnouncementProperties(int reminderDays, int audienceDays) {

    public RankAnnouncementProperties {
        if (reminderDays < 1 || audienceDays < 1) {
            throw new IllegalStateException("app.rank.announcements: reminder-days and audience-days must be positive");
        }
    }
}
