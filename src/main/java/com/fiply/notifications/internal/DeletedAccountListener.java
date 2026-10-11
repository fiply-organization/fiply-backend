package com.fiply.notifications.internal;

import com.fiply.notifications.internal.domain.DeviceTokenRepository;
import com.fiply.notifications.internal.domain.NotificationSettingsRepository;
import com.fiply.shared.events.UserDeletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("notificationsDeletedAccountListener")
@RequiredArgsConstructor
class DeletedAccountListener {

    private final DeviceTokenRepository deviceTokenRepository;
    private final NotificationSettingsRepository settingsRepository;

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        deviceTokenRepository.deleteByUserId(event.userId());
        settingsRepository.findById(event.userId()).ifPresent(settingsRepository::delete);
    }
}
