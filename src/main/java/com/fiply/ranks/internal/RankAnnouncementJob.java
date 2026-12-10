package com.fiply.ranks.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
class RankAnnouncementJob {

    private final RankAnnouncements announcements;
    private final NotificationsApi notifications;

    @Scheduled(cron = "${app.rank.announcements.cron:0 0 10 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    @SchedulerLock(name = "ranks.announcements")
    void announce() {
        List<PushMessage> due = announcements.due();
        if (!due.isEmpty()) {
            notifications.send(due);
            log.info("Sent {} rank season pushes", due.size());
        }
    }
}
