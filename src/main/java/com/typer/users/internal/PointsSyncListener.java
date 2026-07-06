package com.typer.users.internal;

import com.typer.shared.events.UserPointsRecalculatedEvent;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Component
@RequiredArgsConstructor
class PointsSyncListener {

    private final UserRepository userRepository;

    @ApplicationModuleListener
    void onUserPointsRecalculated(UserPointsRecalculatedEvent event) {
        OffsetDateTime calculatedAt = event.calculatedAt().atOffset(ZoneOffset.UTC);
        userRepository.findById(event.userId())
                .filter(user -> isNewer(user, calculatedAt))
                .ifPresent(user -> user.applyPoints(event.totalPoints(), calculatedAt));
    }

    private boolean isNewer(User user, OffsetDateTime calculatedAt) {
        return user.getPointsCalculatedAt() == null || calculatedAt.isAfter(user.getPointsCalculatedAt());
    }
}
