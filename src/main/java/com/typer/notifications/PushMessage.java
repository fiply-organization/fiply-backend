package com.typer.notifications;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record PushMessage(
        UUID userId,
        PushCategory category,
        String titleKey,
        String bodyKey,
        List<String> bodyArgs,
        Map<String, String> data
) {

    public static PushMessage to(UUID userId, PushCategory category, String titleKey, String bodyKey,
                                 List<String> bodyArgs, Map<String, String> data) {
        return new PushMessage(
                userId,
                category,
                titleKey,
                bodyKey,
                bodyArgs == null ? List.of() : List.copyOf(bodyArgs),
                data == null ? Map.of() : Map.copyOf(data));
    }
}
