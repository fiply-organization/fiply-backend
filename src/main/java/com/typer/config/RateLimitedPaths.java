package com.typer.config;

import java.util.List;

final class RateLimitedPaths {

    static final List<String> PREFIXES = List.of("/api/auth/", "/api/me/account/email/");

    private RateLimitedPaths() {
    }

    static boolean covers(String path) {
        return PREFIXES.stream().anyMatch(path::startsWith);
    }
}
