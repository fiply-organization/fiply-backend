package com.typer.notifications.internal;

import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushMessage;
import com.typer.notifications.internal.domain.DeviceToken;
import com.typer.notifications.internal.domain.DeviceTokenRepository;
import com.typer.notifications.internal.domain.NotificationSettings;
import com.typer.notifications.internal.domain.NotificationSettingsRepository;
import com.typer.notifications.internal.push.PushSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final Clock clock;

    @Override
    @Transactional
    public void send(Collection<PushMessage> messages) {
        if (messages.isEmpty()) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        Set<UUID> recipients = messages.stream().map(PushMessage::userId).collect(Collectors.toSet());
        Map<UUID, List<DeviceToken>> devicesByUser = repository.findByUserIdIn(recipients).stream()
                .collect(Collectors.groupingBy(DeviceToken::getUserId));
        Map<UUID, NotificationSettings> settingsByUser = settingsRepository.findByUserIdIn(recipients).stream()
                .collect(Collectors.toMap(NotificationSettings::getUserId, Function.identity()));

        List<PushSender.Delivery> deliveries = new ArrayList<>();
        for (PushMessage message : messages) {
            if (!allows(settingsByUser.get(message.userId()), message, now)) {
                continue;
            }
            for (DeviceToken device : devicesByUser.getOrDefault(message.userId(), List.of())) {
                deliveries.add(new PushSender.Delivery(device.getToken(), device.getPlatform(),
                        message.titleKey(), message.bodyKey(), message.bodyArgs(), message.data()));
            }
        }
        if (deliveries.isEmpty()) {
            return;
        }
        List<String> rejected = pushSender.send(deliveries);
        rejected.forEach(repository::deleteByToken);
        if (!rejected.isEmpty()) {
            log.info("Dropped {} device tokens the provider rejected as unknown", rejected.size());
        }
    }

    private static boolean allows(NotificationSettings settings, PushMessage message, OffsetDateTime now) {
        return settings == null || settings.allows(message.category(), now);
    }
}
