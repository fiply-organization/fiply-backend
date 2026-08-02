package com.typer.notifications.internal;

import com.typer.notifications.DevicePlatform;
import com.typer.notifications.internal.domain.DeviceToken;
import com.typer.notifications.internal.domain.DeviceTokenRepository;
import com.typer.notifications.internal.domain.NotificationSettings;
import com.typer.notifications.internal.domain.NotificationSettingsRepository;
import com.typer.notifications.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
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
                device -> device.seenBy(userId, platform, now),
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
        UUID userId = currentUserPort.currentUserId();
        return settingsRepository.findById(userId)
                .map(settings -> new NotificationSettingsView(settings.isMatchGoals(), settings.isMatchResults()))
                .orElseGet(() -> new NotificationSettingsView(true, true));
    }

    @Transactional
    public NotificationSettingsView changeSettings(boolean matchGoals, boolean matchResults) {
        UUID userId = currentUserPort.currentUserId();
        OffsetDateTime now = OffsetDateTime.now(clock);
        settingsRepository.findById(userId).ifPresentOrElse(
                settings -> settings.change(matchGoals, matchResults, now),
                () -> {
                    NotificationSettings settings = NotificationSettings.defaultsFor(userId, now);
                    settings.change(matchGoals, matchResults, now);
                    settingsRepository.save(settings);
                });
        return new NotificationSettingsView(matchGoals, matchResults);
    }
}
