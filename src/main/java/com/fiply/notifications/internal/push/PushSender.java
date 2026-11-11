package com.fiply.notifications.internal.push;

import com.fiply.notifications.DevicePlatform;

import java.util.List;

public interface PushSender {

    List<String> send(List<Delivery> deliveries);

    record Delivery(String token, DevicePlatform platform, String titleKey, List<String> titleArgs, String bodyKey,
                    List<String> bodyArgs, java.util.Map<String, String> data) {
    }
}
