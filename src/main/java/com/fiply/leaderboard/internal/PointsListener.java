package com.fiply.leaderboard.internal;

import com.fiply.shared.events.UserDeletedEvent;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class PointsListener {

    private final LeaderboardStore store;

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        store.forget(event.userId());
    }

    @ApplicationModuleListener
    void onUserPointsRecalculated(UserPointsRecalculatedEvent event) {
        boolean applied = store.record(event.userId(), event.totalPoints(), event.calculatedAt());
        if (!applied) {
            log.debug("Leaderboard already holds a newer total for user {}, event ignored", event.userId());
        }
    }
}
