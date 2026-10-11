package com.fiply.notifications.internal.adapter;

import com.fiply.notifications.DevicePlatform;
import com.fiply.notifications.internal.DeviceRegistrationService;
import com.fiply.notifications.internal.NotificationSettingsView;
import com.fiply.notifications.internal.domain.DeviceToken;
import com.fiply.notifications.internal.domain.DeviceTokenRepository;
import com.fiply.shared.PersonalDataContributor;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class NotificationsPersonalData implements PersonalDataContributor {

    private final DeviceTokenRepository deviceTokenRepository;
    private final DeviceRegistrationService registrationService;

    @Override
    @Transactional(readOnly = true)
    public PersonalDataSection exportFor(UUID userId) {
        List<Device> devices = deviceTokenRepository.findByUserIdIn(List.of(userId)).stream()
                .map(NotificationsPersonalData::toDevice)
                .toList();
        return new PersonalDataSection("notifications",
                new Notifications(registrationService.settingsOf(userId), devices));
    }

    private static Device toDevice(DeviceToken token) {
        return new Device(token.getPlatform(), token.getCreatedAt(), token.getLastSeenAt());
    }

    private record Notifications(NotificationSettingsView settings, List<Device> devices) {
    }

    private record Device(DevicePlatform platform, OffsetDateTime registeredAt, OffsetDateTime lastSeenAt) {
    }
}
