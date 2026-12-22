package com.fiply.groups.internal;

import com.fiply.groups.internal.port.UserDirectoryPort;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import com.fiply.notifications.PushTexts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
class NoGroupPushJob {

    private static final Duration TIME_TO_FIND_A_GROUP = Duration.ofHours(24);
    private static final PushText TEXT =
            PushText.of("push_v2_no_group_title", List.of(), "push_v2_no_group_body", List.of());

    private final NoGroupPushes pushes;
    private final UserDirectoryPort userDirectory;
    private final NotificationsApi notifications;
    private final Clock clock;

    @Scheduled(cron = "${groups.no-group-push.cron:0 15 10-19 * * *}", zone = "${app.display-zone:Europe/Warsaw}")
    @SchedulerLock(name = "groups.no-group-push")
    void remindPlayersWithoutAGroup() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Collection<UUID> waiting = pushes.waitingAmong(
                notifications.reachable(PushCategory.NO_GROUP, PushTexts.NO_GROUP));
        Collection<UUID> due = userDirectory.playersCreatedBefore(now.minus(TIME_TO_FIND_A_GROUP), waiting);
        List<PushMessage> messages = pushes.claim(due, now).stream().map(NoGroupPushJob::push).toList();
        if (!messages.isEmpty()) {
            notifications.send(messages);
            log.info("Reminded {} players without a group", messages.size());
        }
    }

    private static PushMessage push(UUID userId) {
        return PushMessage.richOnly(userId, PushCategory.NO_GROUP, TEXT, Map.of("type", "NO_GROUP"))
                .requiringPushTexts(PushTexts.NO_GROUP);
    }
}
