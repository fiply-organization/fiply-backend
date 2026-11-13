package com.fiply.notifications.internal;

import com.fiply.notifications.DevicePlatform;
import com.fiply.notifications.PushTexts;
import com.fiply.notifications.internal.domain.DeviceToken;
import com.fiply.notifications.internal.domain.DeviceTokenRepository;
import com.fiply.notifications.internal.domain.NotificationSettings;
import com.fiply.notifications.internal.domain.NotificationSettingsRepository;
import com.fiply.notifications.internal.port.CurrentUserPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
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
    public void register(String token, DevicePlatform platform, Integer pushTexts) {
        int texts = pushTexts == null ? PushTexts.LEGACY : pushTexts;
        UUID userId = currentUserPort.currentUserId();
        OffsetDateTime now = OffsetDateTime.now(clock);
        repository.findByToken(token).ifPresentOrElse(
                device -> {
                    if (!device.getUserId().equals(userId)) {
                        log.info("Device moved from player {} to player {} on {}",
                                device.getUserId(), userId, platform);
                    }
                    device.seenBy(userId, platform, texts, now);
                },
                () -> repository.save(DeviceToken.register(userId, token, platform, texts, now)));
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
        return settingsRepository.findById(userId)
                .map(DeviceRegistrationService::view)
                .orElseGet(NotificationSettingsView::allowingEverything);
    }

    @Transactional
    public NotificationSettingsView changeSettings(PushSwitches switches) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        NotificationSettings settings = existingOrDefaults(now);
        settings.change(switches, now);
        return view(settings);
    }

    private NotificationSettings existingOrDefaults(OffsetDateTime now) {
        UUID userId = currentUserPort.currentUserId();
        return settingsRepository.findById(userId)
                .orElseGet(() -> settingsRepository.save(NotificationSettings.defaultsFor(userId, now)));
    }

    private static NotificationSettingsView view(NotificationSettings settings) {
        return new NotificationSettingsView(settings.isMatchStart(), settings.isMatchGoals(), settings.isMatchResults(),
                settings.isFriends(), settings.isGroups(), settings.isGroupInvites(), settings.isMatchLineups());
    }
}
