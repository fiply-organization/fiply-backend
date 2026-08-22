package com.typer.notifications.internal;

import com.typer.notifications.internal.domain.DeviceTokenRepository;
import com.typer.notifications.internal.domain.NotificationSettingsRepository;
import com.typer.shared.events.UserDeletedEvent;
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
