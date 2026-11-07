package com.fiply.users.internal.domain;

import java.util.Locale;

public enum ClientKind {
    ANDROID,
    IOS,
    WEB,
    OTHER;

    public static ClientKind fromUserAgent(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return OTHER;
        }
        String agent = userAgent.toLowerCase(Locale.ROOT);
        if (agent.contains("okhttp")) {
            return ANDROID;
        }
        if (agent.contains("cfnetwork") || agent.contains("darwin")) {
            return IOS;
        }
        if (agent.startsWith("mozilla/")) {
            return WEB;
        }
        return OTHER;
    }
}
