package com.typer.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final List<String> LIMITED_PATH_PREFIXES = List.of("/api/auth/", "/api/me/account/email/");
    private static final String KEY_PREFIX = "rl:auth:";

    private final StringRedisTemplate redis;
    private final int limit;
    private final Duration window;

    AuthRateLimitFilter(StringRedisTemplate redis,
                        @Value("${app.auth.rate-limit.requests:20}") int limit,
                        @Value("${app.auth.rate-limit.window:60s}") Duration window) {
        this.redis = redis;
        this.limit = limit;
        this.window = window;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod()) && limited(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isOverLimit(request.getRemoteAddr())) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write(
                    "{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,"
                            + "\"detail\":\"Too many requests\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean limited(String path) {
        return LIMITED_PATH_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private boolean isOverLimit(String clientIp) {
        try {
            long bucket = Instant.now().getEpochSecond() / window.toSeconds();
            String key = KEY_PREFIX + clientIp + ":" + bucket;
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redis.expire(key, window);
            }
            return count != null && count > limit;
        } catch (RuntimeException e) {
            log.warn("Auth rate-limit check failed, allowing request (fail-open): {}", e.getMessage());
            return false;
        }
    }
}
