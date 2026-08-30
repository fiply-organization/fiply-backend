package com.typer.achievements.internal;

import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushCategory;
import com.typer.notifications.PushMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
class AchievementNotifier {

    private static final String TITLE_KEY = "push.achievement.unlocked.title";
    private static final String BODY_KEY = "push.achievement.unlocked.body";

    private final NotificationsApi notifications;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onAchievementsUnlocked(AchievementsUnlocked event) {
        notifications.send(event.codes().stream()
                .map(code -> PushMessage.to(
                        event.userId(),
                        PushCategory.ACHIEVEMENT_UNLOCKED,
                        TITLE_KEY,
                        BODY_KEY,
                        List.of(code.name()),
                        Map.of("achievement", code.name())))
                .toList());
    }
}
