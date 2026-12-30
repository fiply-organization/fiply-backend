package com.fiply.achievements.internal;

import com.fiply.shared.events.UserDeletedEvent;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class BadgeListener {

    private final BadgeService badgeService;

    @ApplicationModuleListener
    void onPointsRecalculated(UserPointsRecalculatedEvent event) {
        badgeService.awardEarned(event.userId());
    }

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        badgeService.forget(event.userId());
    }
}
