package com.typer.notifications.internal;

import com.typer.notifications.DevicePlatform;
import com.typer.notifications.internal.domain.DeviceToken;
import com.typer.notifications.internal.domain.DeviceTokenRepository;
import com.typer.notifications.internal.domain.NotificationSettings;
import com.typer.notifications.internal.domain.NotificationSettingsRepository;
import com.typer.notifications.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeviceRegistrationService {

    private final DeviceTokenRepository repository;
    private final NotificationSettingsRepository settingsRepository;
    private final CurrentUserPort currentUserPort;
    private final Clock clock;

    @Transactional
    public void register(String token, DevicePlatform platform) {
        UUID userId = currentUserPort.currentUserId();
        OffsetDateTime now = OffsetDateTime.now(clock);
        repository.findByToken(token).ifPresentOrElse(
                device -> {
                    if (!device.getUserId().equals(userId)) {
                        log.info("Device moved from player {} to player {} on {}",
                                device.getUserId(), userId, platform);
                    }
                    device.seenBy(userId, platform, now);
                },
                () -> repository.save(DeviceToken.register(userId, token, platform, now)));
    }

    @Transactional
    public void unregister(String token) {
        UUID userId = currentUserPort.currentUserId();
        repository.findByToken(token)
                .filter(device -> device.getUserId().equals(userId))
                .ifPresent(repository::delete);
    }

    @Transactional(readOnly = true)
    public NotificationSettingsView settings() {
        return settingsOf(currentUserPort.currentUserId());
    }

    @Transactional(readOnly = true)
    public NotificationSettingsView settingsOf(UUID userId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        return settingsRepository.findById(userId)
                .map(settings -> view(settings, now))
                .orElseGet(NotificationSettingsView::allowingEverything);
    }

    @Transactional
    public NotificationSettingsView changeSettings(boolean matchGoals, boolean matchResults,
                                                   boolean achievements) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        NotificationSettings settings = existingOrDefaults(now);
        settings.change(matchGoals, matchResults, achievements, now);
        return view(settings, now);
    }

    @Transactional
    public NotificationSettingsView mute(Duration duration) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        NotificationSettings settings = existingOrDefaults(now);
        settings.mute(duration == null ? null : now.plus(duration), now);
        return view(settings, now);
    }

    @Transactional
    public NotificationSettingsView unmute() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        NotificationSettings settings = existingOrDefaults(now);
        settings.unmute(now);
        return view(settings, now);
    }

    private NotificationSettings existingOrDefaults(OffsetDateTime now) {
        UUID userId = currentUserPort.currentUserId();
        return settingsRepository.findById(userId)
                .orElseGet(() -> settingsRepository.save(NotificationSettings.defaultsFor(userId, now)));
    }

    private static NotificationSettingsView view(NotificationSettings settings, OffsetDateTime now) {
        return new NotificationSettingsView(settings.isMatchGoals(), settings.isMatchResults(),
                settings.isAchievements(), settings.isMutedAt(now), settings.mutedUntilAt(now));
    }
}
