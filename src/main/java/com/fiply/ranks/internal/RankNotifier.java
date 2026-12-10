package com.fiply.ranks.internal;

import com.fiply.notifications.NotificationsApi;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Component
@RequiredArgsConstructor
class RankNotifier {

    private final NotificationsApi notifications;

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onMilestone(RankMilestoneReached event) {
        notifications.send(List.of(RankPushes.milestone(event)));
    }
}
