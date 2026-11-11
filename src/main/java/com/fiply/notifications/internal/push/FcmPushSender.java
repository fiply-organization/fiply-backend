package com.fiply.notifications.internal.push;

import com.google.firebase.ErrorCode;
import com.google.firebase.FirebaseException;
import com.google.firebase.IncomingHttpResponse;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.AndroidNotification;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.ApsAlert;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import com.google.firebase.messaging.WebpushConfig;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component("fcmPushSender")
@ConditionalOnExpression("!'${fcm.credentials-path:}'.isEmpty() or !'${fcm.credentials-base64:}'.isEmpty()")
@RequiredArgsConstructor
@Slf4j
class FcmPushSender implements PushSender {

    private static final int BATCH_LIMIT = 500;
    private static final String TITLE_KEY_DATA = "titleKey";
    private static final String TITLE_ARGS_DATA = "titleArgs";
    private static final String BODY_KEY_DATA = "bodyKey";
    private static final String BODY_ARGS_DATA = "bodyArgs";
    private static final String ARG_SEPARATOR = String.valueOf((char) 0x1F);
    private static final String DELIVERIES_METRIC = "push.deliveries";

    private final FirebaseMessaging messaging;
    private final MeterRegistry meters;

    @Override
    public List<String> send(List<Delivery> deliveries) {
        List<String> unregistered = new ArrayList<>();
        for (int start = 0; start < deliveries.size(); start += BATCH_LIMIT) {
            List<Delivery> batch = deliveries.subList(start, Math.min(start + BATCH_LIMIT, deliveries.size()));
            unregistered.addAll(sendBatch(batch));
        }
        return unregistered;
    }

    private List<String> sendBatch(List<Delivery> batch) {
        List<Message> messages = batch.stream().map(FcmPushSender::toMessage).toList();
        BatchResponse response;
        try {
            response = messaging.sendEach(messages);
        } catch (FirebaseMessagingException e) {
            log.error("Firebase rejected a batch of {} messages", batch.size(), e);
            batch.forEach(delivery -> count(delivery, "failed"));
            return List.of();
        }
        List<String> unregistered = new ArrayList<>();
        List<SendResponse> results = response.getResponses();
        boolean projectReachable = results.size() == 1 || results.stream().anyMatch(SendResponse::isSuccessful);
        for (int index = 0; index < results.size(); index++) {
            SendResponse result = results.get(index);
            Delivery delivery = batch.get(index);
            if (result.isSuccessful()) {
                count(delivery, "sent");
                continue;
            }
            if (forgetToken(result.getException(), projectReachable)) {
                unregistered.add(delivery.token());
                count(delivery, "unregistered");
            } else {
                log.warn("Firebase could not deliver a message: {}", describe(result));
                count(delivery, "failed");
            }
        }
        return unregistered;
    }

    private void count(Delivery delivery, String outcome) {
        Counter.builder(DELIVERIES_METRIC)
                .description("Push messages handed to Firebase, by how Firebase answered")
                .tag("platform", delivery.platform().name().toLowerCase(Locale.ROOT))
                .tag("outcome", outcome)
                .register(meters)
                .increment();
    }

    static boolean forgetToken(FirebaseMessagingException e, boolean projectReachable) {
        if (e == null) {
            return false;
        }
        MessagingErrorCode code = e.getMessagingErrorCode();
        if (code == null) {
            return projectReachable && e.getErrorCode() == ErrorCode.NOT_FOUND;
        }
        return code == MessagingErrorCode.UNREGISTERED;
    }

    private static String describe(SendResponse result) {
        return result.getException() == null ? "unknown error" : describe(result.getException());
    }

    static String describe(FirebaseException e) {
        IncomingHttpResponse response = e.getHttpResponse();
        MessagingErrorCode messagingCode = e instanceof FirebaseMessagingException messaging
                ? messaging.getMessagingErrorCode() : null;
        return "%s (code %s, messaging code %s, HTTP %s, cause %s): %s".formatted(
                e.getMessage(),
                e.getErrorCode(),
                messagingCode,
                response == null ? null : response.getStatusCode(),
                e.getCause() == null ? null : e.getCause().getClass().getSimpleName(),
                response == null ? null : response.getContent());
    }

    private static Message toMessage(Delivery delivery) {
        Message.Builder message = Message.builder()
                .setToken(delivery.token())
                .putAllData(delivery.data());
        return switch (delivery.platform()) {
            case ANDROID -> message.setAndroidConfig(androidConfig(delivery)).build();
            case IOS -> message.setApnsConfig(apnsConfig(delivery)).build();
            case WEB -> message.setWebpushConfig(webpushConfig(delivery)).build();
        };
    }

    private static AndroidConfig androidConfig(Delivery delivery) {
        return AndroidConfig.builder()
                .setNotification(AndroidNotification.builder()
                        .setTitleLocalizationKey(delivery.titleKey())
                        .addAllTitleLocalizationArgs(delivery.titleArgs())
                        .setBodyLocalizationKey(delivery.bodyKey())
                        .addAllBodyLocalizationArgs(delivery.bodyArgs())
                        .build())
                .build();
    }

    private static ApnsConfig apnsConfig(Delivery delivery) {
        return ApnsConfig.builder()
                .setAps(Aps.builder()
                        .setAlert(ApsAlert.builder()
                                .setTitleLocalizationKey(delivery.titleKey())
                                .addAllTitleLocArgs(delivery.titleArgs())
                                .setLocalizationKey(delivery.bodyKey())
                                .addAllLocalizationArgs(delivery.bodyArgs())
                                .build())
                        .build())
                .build();
    }

    private static WebpushConfig webpushConfig(Delivery delivery) {
        return WebpushConfig.builder()
                .putData(TITLE_KEY_DATA, delivery.titleKey())
                .putData(TITLE_ARGS_DATA, String.join(ARG_SEPARATOR, delivery.titleArgs()))
                .putData(BODY_KEY_DATA, delivery.bodyKey())
                .putData(BODY_ARGS_DATA, String.join(ARG_SEPARATOR, delivery.bodyArgs()))
                .build();
    }
}
