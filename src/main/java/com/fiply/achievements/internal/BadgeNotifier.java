package com.fiply.achievements.internal;

import com.fiply.notifications.NotificationsApi;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Component
@RequiredArgsConstructor
class BadgeNotifier {

    private final NotificationsApi notifications;

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void onBadgeEarned(BadgeEarned event) {
        notifications.send(List.of(BadgePushes.earned(event.userId(), event.month())));
    }
}
