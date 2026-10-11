package com.fiply.users.internal.web;

import com.fiply.users.internal.identity.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import java.time.Duration;
import java.util.Optional;

@Component
@RequiredArgsConstructor
class RefreshCookie {

    static final String TRANSPORT_HEADER = "X-Auth-Transport";
    private static final String COOKIE_TRANSPORT = "cookie";
    private static final String NAME = "refresh_token";
    private static final String PATH = "/api/auth";

    private final AuthProperties properties;

    boolean wanted(HttpServletRequest request) {
        return COOKIE_TRANSPORT.equalsIgnoreCase(request.getHeader(TRANSPORT_HEADER));
    }

    boolean present(HttpServletRequest request) {
        return read(request).isPresent();
    }

    Optional<String> read(HttpServletRequest request) {
        return Optional.ofNullable(WebUtils.getCookie(request, NAME))
                .map(jakarta.servlet.http.Cookie::getValue)
                .filter(val -> !val.isBlank());
    }

    ResponseCookie issue(String rawToken) {
        return base().value(rawToken).maxAge(properties.refreshTtl()).build();
    }

    ResponseCookie clear() {
        return base().value("").maxAge(Duration.ZERO).build();
    }

    private ResponseCookie.ResponseCookieBuilder base() {
        return ResponseCookie.from(NAME)
                .httpOnly(true)
                .secure(properties.cookie().secure())
                .sameSite(properties.cookie().sameSite())
                .path(PATH);
    }
}
