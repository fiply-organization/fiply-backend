package com.fiply.notifications;

import java.util.List;

public record PushText(String titleKey, List<String> titleArgs, String bodyKey, List<String> bodyArgs) {

    public static PushText announcement(String title, String body) {
        return of("push_v2_announcement_title", List.of(title), "push_v2_announcement_body", List.of(body));
    }

    public static PushText of(String titleKey, List<String> titleArgs, String bodyKey, List<String> bodyArgs) {
        return new PushText(
                titleKey,
                titleArgs == null ? List.of() : List.copyOf(titleArgs),
                bodyKey,
                bodyArgs == null ? List.of() : List.copyOf(bodyArgs));
    }
}
