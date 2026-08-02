package com.typer.notifications.internal;

import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushMessage;
import com.typer.notifications.internal.domain.DeviceToken;
import com.typer.notifications.internal.domain.DeviceTokenRepository;
import com.typer.notifications.internal.push.PushSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
class NotificationsApiImpl implements NotificationsApi {

    private final DeviceTokenRepository repository;
    private final PushSender pushSender;

    @Override
    @Transactional
    public void send(Collection<PushMessage> messages) {
        if (messages.isEmpty()) {
            return;
        }
        Map<UUID, List<DeviceToken>> devicesByUser = repository
                .findByUserIdIn(messages.stream().map(PushMessage::userId).collect(Collectors.toSet())).stream()
                .collect(Collectors.groupingBy(DeviceToken::getUserId));

        List<PushSender.Delivery> deliveries = new ArrayList<>();
        for (PushMessage message : messages) {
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
}
