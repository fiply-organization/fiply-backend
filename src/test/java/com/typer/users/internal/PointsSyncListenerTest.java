package com.typer.users.internal;

import com.typer.shared.events.UserPointsRecalculatedEvent;
import com.typer.users.internal.domain.User;
import com.typer.users.internal.domain.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PointsSyncListenerTest {

    @Mock
    UserRepository userRepository;

    private User user() {
        return User.provision("kc-sub", "loki", "loki@example.com");
    }

    @Test
    void appliesPoints_whenNoWatermarkYet() {
        User user = user();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        new PointsSyncListener(userRepository).onUserPointsRecalculated(
                new UserPointsRecalculatedEvent(user.getId(), 15, Instant.parse("2026-07-06T12:00:00Z")));

        assertThat(user.getPoints()).isEqualTo(15);
        assertThat(user.getPointsCalculatedAt()).isEqualTo(OffsetDateTime.parse("2026-07-06T12:00:00Z"));
    }

    @Test
    void appliesPoints_whenEventIsNewer() {
        User user = user();
        user.applyPoints(20, OffsetDateTime.parse("2026-07-06T12:00:00Z"));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        new PointsSyncListener(userRepository).onUserPointsRecalculated(
                new UserPointsRecalculatedEvent(user.getId(), 30, Instant.parse("2026-07-06T13:00:00Z")));

        assertThat(user.getPoints()).isEqualTo(30);
    }

    @Test
    void ignoresPoints_whenEventIsOlderThanWatermark() {
        User user = user();
        user.applyPoints(20, OffsetDateTime.parse("2026-07-06T12:00:00Z"));
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        new PointsSyncListener(userRepository).onUserPointsRecalculated(
                new UserPointsRecalculatedEvent(user.getId(), 99, Instant.parse("2026-07-06T11:00:00Z")));

        assertThat(user.getPoints()).isEqualTo(20);
    }
}
