package com.fiply.users.internal.identity;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Slf4j
@Component
class ReviewAccountLock {

    private static final String KEY = "auth:review:failures";

    private static final RedisScript<Long> COUNT_FAILURE = new DefaultRedisScript<>("""
            local failures = redis.call('INCR', KEYS[1])
            if failures == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return failures
            """, Long.class);

    private final StringRedisTemplate redis;
    private final int maxFailures;
    private final Duration window;

    ReviewAccountLock(StringRedisTemplate redis,
                      @Value("${app.auth.review.max-failures:10}") int maxFailures,
                      @Value("${app.auth.review.failure-window:24h}") Duration window) {
        this.redis = redis;
        this.maxFailures = maxFailures;
        this.window = window;
    }

    boolean isLocked() {
        try {
            String failures = redis.opsForValue().get(KEY);
            return failures != null && Long.parseLong(failures) >= maxFailures;
        } catch (RuntimeException e) {
            log.warn("Review account lock unavailable, refusing the review sign-in (fail-closed): {}",
                    e.getMessage());
            return true;
        }
    }

    void recordFailure() {
        try {
            Long failures = redis.execute(COUNT_FAILURE, List.of(KEY), String.valueOf(window.toMillis()));
            if (failures != null && failures == maxFailures) {
                log.warn("Review account locked after {} wrong codes for {}", maxFailures, window);
            }
        } catch (RuntimeException e) {
            log.warn("Review account failure could not be counted: {}", e.getMessage());
        }
    }
}
