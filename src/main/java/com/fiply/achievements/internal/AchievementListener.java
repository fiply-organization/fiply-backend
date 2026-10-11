package com.fiply.achievements.internal;

import com.fiply.shared.events.UserDeletedEvent;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AchievementListener {

    private final AchievementService achievementService;

    @ApplicationModuleListener
    void onPointsRecalculated(UserPointsRecalculatedEvent event) {
        achievementService.unlockEarned(event.userId());
    }

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        achievementService.forget(event.userId());
    }
}
