package com.fiply.users.internal.identity;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class SuspendedAccounts {

    private static final String KEY_PREFIX = "users:suspended:";

    private final StringRedisTemplate redis;

    public void mark(UUID userId) {
        redis.opsForValue().set(KEY_PREFIX + userId, "1");
    }

    public void clear(UUID userId) {
        redis.delete(KEY_PREFIX + userId);
    }

    public boolean isSuspended(String userId) {
        try {
            return Boolean.TRUE.equals(redis.hasKey(KEY_PREFIX + userId));
        } catch (RuntimeException e) {
            log.warn("Suspension check failed, allowing request (fail-open): {}", e.getMessage());
            return false;
        }
    }
}
