package com.fiply.users.internal;

import com.fiply.shared.events.UserPointsRecalculatedEvent;
import com.fiply.users.internal.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.time.ZoneOffset;

@Component
@RequiredArgsConstructor
@Slf4j
class PointsSyncListener {

    private final UserRepository userRepository;

    @ApplicationModuleListener
    void onUserPointsRecalculated(UserPointsRecalculatedEvent event) {
        int updated = userRepository.applyPointsIfNewer(
                event.userId(),
                event.totalPoints(),
                event.calculatedAt().atOffset(ZoneOffset.UTC));
        if (updated == 0) {
            log.debug("User {} already holds a total at least as fresh, event ignored", event.userId());
        }
    }
}
