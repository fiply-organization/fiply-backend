package com.fiply.achievements.internal;

import com.fiply.achievements.internal.port.CurrentUserPort;
import com.fiply.notifications.NotificationsApi;
import com.fiply.shared.events.AdminActionEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class AdminBadgeTestPushService {

    private final NotificationsApi notifications;
    private final CurrentUserPort currentUserPort;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final Clock clock;
    private final ZoneId zone;

    AdminBadgeTestPushService(NotificationsApi notifications, CurrentUserPort currentUserPort,
                              ApplicationEventPublisher eventPublisher, TransactionOperations transactions,
                              Clock clock, @Value("${app.display-zone:Europe/Warsaw}") String displayZone) {
        this.notifications = notifications;
        this.currentUserPort = currentUserPort;
        this.eventPublisher = eventPublisher;
        this.transactions = transactions;
        this.clock = clock;
        this.zone = ZoneId.of(displayZone);
    }

    public String send(UUID userId) {
        UUID adminId = currentUserPort.currentUserId();
        YearMonth month = YearMonth.now(clock.withZone(zone));
        notifications.send(List.of(BadgePushes.earned(userId, month)));
        transactions.executeWithoutResult(status -> eventPublisher.publishEvent(AdminActionEvent.of(adminId,
                "TEST_BADGE_PUSH", "USER", userId, month.toString(), OffsetDateTime.now(clock))));
        log.info("Admin {} sent a test badge push to user {}", adminId, userId);
        return month.toString();
    }
}
