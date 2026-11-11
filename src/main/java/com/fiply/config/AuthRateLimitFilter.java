package com.fiply.config;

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
import org.springframework.web.util.UrlPathHelper;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

@Slf4j
@Component
class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final String KEY_PREFIX = "rl:auth:";
    private static final int IPV6_BYTES = 16;
    private static final int IPV6_NETWORK_BYTES = 8;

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
        return CorsUtils.isPreFlightRequest(request) || !RateLimitedPaths.covers(UrlPathHelper.defaultInstance.getPathWithinApplication(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isOverLimit(clientKey(request.getRemoteAddr()))) {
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

    private long secondsUntilWindowResets() {
        long windowSeconds = window.toSeconds();
        return windowSeconds - Math.floorMod(Instant.now().getEpochSecond(), windowSeconds);
    }

    static String clientKey(String remoteAddress) {
        if (remoteAddress == null || remoteAddress.indexOf(':') < 0) {
            return remoteAddress;
        }
        try {
            byte[] address = InetAddress.ofLiteral(remoteAddress).getAddress();
            if (address.length != IPV6_BYTES) {
                return remoteAddress;
            }
            return HexFormat.of().formatHex(address, 0, IPV6_NETWORK_BYTES) + "::/64";
        } catch (IllegalArgumentException e) {
            return remoteAddress;
        }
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
