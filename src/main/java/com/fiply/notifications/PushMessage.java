package com.fiply.notifications;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public record PushMessage(
        UUID userId,
        PushCategory category,
        String titleKey,
        String bodyKey,
        List<String> bodyArgs,
        Map<String, String> data,
        PushText richText
) {

    public static PushMessage to(UUID userId, PushCategory category, String titleKey, String bodyKey,
                                 List<String> bodyArgs, Map<String, String> data) {
        return new PushMessage(
                userId,
                category,
                titleKey,
                bodyKey,
                bodyArgs == null ? List.of() : List.copyOf(bodyArgs),
                data == null ? Map.of() : Map.copyOf(data),
                null);
    }

    public static PushMessage richOnly(UUID userId, PushCategory category, PushText richText,
                                       Map<String, String> data) {
        return new PushMessage(userId, category, null, null, List.of(),
                data == null ? Map.of() : Map.copyOf(data), richText);
    }

    public PushMessage withRichText(PushText richText) {
        return new PushMessage(userId, category, titleKey, bodyKey, bodyArgs, data, richText);
    }

    public Optional<PushText> textFor(int pushTexts) {
        if (richText != null && pushTexts >= PushTexts.RICH) {
            return Optional.of(richText);
        }
        if (titleKey == null) {
            return Optional.empty();
        }
        return Optional.of(PushText.of(titleKey, List.of(), bodyKey, bodyArgs));
    }
}
