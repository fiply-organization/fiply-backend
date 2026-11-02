package com.fiply.config;

import java.util.List;
import java.util.Set;

final class RateLimitedPaths {

    static final List<String> PREFIXES = List.of("/api/auth/", "/api/me/account/email/", "/api/petition-signatures",
            "/api/me/friends/by-login");
    static final Set<String> EXEMPT = Set.of("/api/auth/refresh");

    private RateLimitedPaths() {
    }

    static boolean covers(String path) {
        return !EXEMPT.contains(path) && PREFIXES.stream().anyMatch(path::startsWith);
    }
}
