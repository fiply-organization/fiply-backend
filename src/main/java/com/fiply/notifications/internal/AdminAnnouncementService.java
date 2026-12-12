package com.fiply.notifications.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushTexts;
import com.fiply.notifications.internal.domain.DeviceTokenRepository;
import com.fiply.notifications.internal.port.CurrentUserPort;
import com.fiply.shared.events.AdminActionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminAnnouncementService {

    private static final int BATCH = 500;

    private final DeviceTokenRepository deviceRepository;
    private final NotificationsApi notifications;
    private final CurrentUserPort currentUserPort;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final Clock clock;

    public int announceToEveryone(String title, String body) {
        UUID adminId = currentUserPort.currentUserId();
        List<UUID> recipients = deviceRepository.findUserIdsWithPushTextsAtLeast(PushTexts.ANNOUNCEMENTS);
        for (int from = 0; from < recipients.size(); from += BATCH) {
            notifications.send(recipients.subList(from, Math.min(from + BATCH, recipients.size())).stream()
                    .map(userId -> PushMessage.announcement(userId, title.trim(), body.trim()))
                    .toList());
        }
        transactions.executeWithoutResult(status -> eventPublisher.publishEvent(AdminActionEvent.of(adminId,
                "ANNOUNCE", "SETTING", "everyone", recipients.size() + " players: " + title.trim(),
                OffsetDateTime.now(clock))));
        log.info("Admin {} sent an announcement to {} players", adminId, recipients.size());
        return recipients.size();
    }
}
