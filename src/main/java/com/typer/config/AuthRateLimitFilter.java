package com.typer.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final List<String> LIMITED_PATH_PREFIXES = List.of("/api/auth/", "/api/me/account/email/");
    private static final String KEY_PREFIX = "rl:auth:";

    private static final RedisScript<Long> COUNT_IN_WINDOW = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final int limit;
    private final Duration window;

    AuthRateLimitFilter(StringRedisTemplate redis, ObjectMapper objectMapper, AuthRateLimitProperties properties) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.limit = properties.requests();
        this.window = properties.window();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return CorsUtils.isPreFlightRequest(request) || !limited(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isOverLimit(request.getRemoteAddr())) {
            long retryAfter = secondsUntilWindowResets();
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter));
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getWriter(),
                    ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "Too many requests"));
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean limited(String path) {
        return LIMITED_PATH_PREFIXES.stream().anyMatch(path::startsWith);
    }

    private long secondsUntilWindowResets() {
        long windowSeconds = window.toSeconds();
        return windowSeconds - Math.floorMod(Instant.now().getEpochSecond(), windowSeconds);
    }

    private boolean isOverLimit(String clientIp) {
        try {
            long bucket = Instant.now().getEpochSecond() / window.toSeconds();
            String key = KEY_PREFIX + clientIp + ":" + bucket;
            Long count = redis.execute(COUNT_IN_WINDOW, List.of(key), String.valueOf(window.toMillis()));
            return count != null && count > limit;
        } catch (RuntimeException e) {
            log.warn("Auth rate-limit check failed, allowing request (fail-open): {}", e.getMessage());
            return false;
        }
    }
}
