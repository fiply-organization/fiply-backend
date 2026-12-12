package com.fiply.users.internal.identity;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class SuspendedAccounts {

    private static final String KEY_PREFIX = "users:suspended:";
    private static final String DELETED = "deleted";

    private final StringRedisTemplate redis;

    public void mark(UUID userId) {
        redis.opsForValue().set(KEY_PREFIX + userId, "1");
    }

    public void mark(UUID userId, Duration lasting) {
        redis.opsForValue().set(KEY_PREFIX + userId, "1", lasting);
    }

    public void markDeleted(UUID userId, Duration outlivingTokens) {
        redis.opsForValue().set(KEY_PREFIX + userId, DELETED, outlivingTokens);
    }

    public void clear(UUID userId) {
        redis.delete(KEY_PREFIX + userId);
    }

    public Block blockOf(String userId) {
        String marker;
        try {
            marker = redis.opsForValue().get(KEY_PREFIX + userId);
        } catch (RuntimeException e) {
            log.warn("Suspension check failed, allowing request (fail-open): {}", e.getMessage());
            return Block.NONE;
        }
        if (marker == null) {
            return Block.NONE;
        }
        return DELETED.equals(marker) ? Block.DELETED : Block.SUSPENDED;
    }

    public enum Block {
        NONE,
        SUSPENDED,
        DELETED
    }
}
