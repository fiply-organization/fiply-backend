package com.typer.users.internal;

import com.typer.shared.events.UserPointsRecalculatedEvent;
import com.typer.users.internal.domain.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PointsSyncListenerTest {

    @Mock
    UserRepository userRepository;

    @Test
    void handsTheEventToTheConditionalUpdateWithTheStampItCarries() {
        UUID userId = UUID.randomUUID();

        new PointsSyncListener(userRepository).onUserPointsRecalculated(
                new UserPointsRecalculatedEvent(userId, 15, Instant.parse("2026-07-06T12:00:00Z")));

        verify(userRepository).applyPointsIfNewer(userId, 15, OffsetDateTime.parse("2026-07-06T12:00:00Z"));
    }
}
