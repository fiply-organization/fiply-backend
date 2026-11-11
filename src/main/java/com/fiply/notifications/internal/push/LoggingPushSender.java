package com.fiply.notifications.internal.push;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnExpression("'${fcm.credentials-path:}'.isEmpty() and '${fcm.credentials-base64:}'.isEmpty()")
@Slf4j
class LoggingPushSender implements PushSender {

    @Override
    public List<String> send(List<Delivery> deliveries) {
        for (Delivery delivery : deliveries) {
            log.info("Push not sent, no provider configured: {} {}/{} {} to a {} device",
                    delivery.titleKey(), delivery.titleArgs(), delivery.bodyKey(), delivery.bodyArgs(),
                    delivery.platform());
        }
        return List.of();
    }
}
