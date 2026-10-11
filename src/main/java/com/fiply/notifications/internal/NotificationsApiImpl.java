package com.fiply.notifications.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.internal.domain.DeviceToken;
import com.fiply.notifications.internal.domain.DeviceTokenRepository;
import com.fiply.notifications.internal.domain.NotificationSettings;
import com.fiply.notifications.internal.domain.NotificationSettingsRepository;
import com.fiply.notifications.internal.push.PushSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
class NotificationsApiImpl implements NotificationsApi {

    private final DeviceTokenRepository repository;
    private final NotificationSettingsRepository settingsRepository;
    private final PushSender pushSender;
    private final DeviceTokenRetirement retirement;
    private final Clock clock;

    @Override
    public void send(Collection<PushMessage> messages) {
        if (messages.isEmpty()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Set<UUID> recipients = messages.stream().map(PushMessage::userId).collect(Collectors.toSet());
        Map<UUID, NotificationSettings> settingsByUser = settingsRepository.findByUserIdIn(recipients).stream()
                .collect(Collectors.toMap(NotificationSettings::getUserId, Function.identity()));

        List<PushMessage> wanted = messages.stream()
                .filter(message -> allows(settingsByUser.get(message.userId()), message, now))
                .toList();
        if (wanted.isEmpty()) {
            return;
        }
        Set<UUID> stillListening = wanted.stream().map(PushMessage::userId).collect(Collectors.toSet());
        Map<UUID, List<DeviceToken>> devicesByUser = repository.findByUserIdIn(stillListening).stream()
                .collect(Collectors.groupingBy(DeviceToken::getUserId));

        List<PushSender.Delivery> deliveries = new ArrayList<>();
        for (PushMessage message : wanted) {
            for (DeviceToken device : devicesByUser.getOrDefault(message.userId(), List.of())) {
                deliveries.add(new PushSender.Delivery(device.getToken(), device.getPlatform(),
                        message.titleKey(), message.bodyKey(), message.bodyArgs(), message.data()));
            }
        }
        if (deliveries.isEmpty()) {
            return;
        }
        List<String> rejected = pushSender.send(deliveries);
        int retired = retirement.retire(rejected);
        if (retired > 0) {
            log.info("Dropped {} device tokens the provider rejected as unknown", retired);
        }
    }

    private static boolean allows(NotificationSettings settings, PushMessage message, OffsetDateTime now) {
        return settings == null || settings.allows(message.category(), now);
    }
}
