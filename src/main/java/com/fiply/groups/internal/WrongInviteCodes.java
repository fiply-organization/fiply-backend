package com.fiply.groups.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
class WrongInviteCodes {

    private static final String KEY_PREFIX = "groups:wrong-invite-codes:";

    private static final RedisScript<Long> COUNT_AND_EXTEND = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            redis.call('PEXPIRE', KEYS[1], ARGV[1])
            return count
            """, Long.class);

    private final StringRedisTemplate redis;

    void requireNotLocked(UUID userId) {
        Duration retryAfter = lockLeft(userId);
        if (retryAfter != null) {
            throw new TooManyWrongCodesException(retryAfter);
        }
    }

    void recordWrong(UUID userId) {
        try {
            redis.execute(COUNT_AND_EXTEND, List.of(key(userId)),
                    String.valueOf(GroupLimits.WRONG_CODE_LOCK.toMillis()));
        } catch (RuntimeException e) {
            log.warn("Could not count a wrong invite code (fail-open): {}", e.getMessage());
        }
    }

    void clear(UUID userId) {
        try {
            redis.delete(key(userId));
        } catch (RuntimeException e) {
            log.warn("Could not clear wrong invite codes (fail-open): {}", e.getMessage());
        }
    }

    private Duration lockLeft(UUID userId) {
        try {
            String count = redis.opsForValue().get(key(userId));
            if (count == null || Long.parseLong(count) < GroupLimits.WRONG_CODES_IN_A_ROW) {
                return null;
            }
            Long millis = redis.getExpire(key(userId), TimeUnit.MILLISECONDS);
            return Duration.ofMillis(millis == null || millis < 0 ? GroupLimits.WRONG_CODE_LOCK.toMillis() : millis);
        } catch (RuntimeException e) {
            log.warn("Wrong invite code check failed, allowing the attempt (fail-open): {}", e.getMessage());
            return null;
        }
    }

    private static String key(UUID userId) {
        return KEY_PREFIX + userId;
    }
}
