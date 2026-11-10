package com.fiply.users.internal.identity;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
class EmailCodeAttemptBudget {

    private static final String KEY_PREFIX = "auth:codeattempts:";

    private static final RedisScript<Long> COUNT_IN_WINDOW = new DefaultRedisScript<>("""
            local used = redis.call('INCR', KEYS[1])
            if used == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return used
            """, Long.class);

    private final StringRedisTemplate redis;
    private final AuthProperties properties;

    int spendOne(String email, EmailCodePurpose purpose, int allowed) {
        Long used;
        try {
            used = redis.execute(COUNT_IN_WINDOW, List.of(key(email, purpose)),
                    String.valueOf(properties.emailCodeTtl().toMillis()));
        } catch (RuntimeException e) {
            log.warn("Email code attempt budget unavailable, reporting the full allowance: {}", e.getMessage());
            return allowed;
        }
        if (used == null) {
            return allowed;
        }
        return (int) Math.max(0, allowed - used);
    }

    void refill(String email, EmailCodePurpose purpose) {
        try {
            redis.delete(key(email, purpose));
        } catch (RuntimeException e) {
            log.warn("Email code attempt budget refill failed: {}", e.getMessage());
        }
    }

    private static String key(String email, EmailCodePurpose purpose) {
        return KEY_PREFIX + purpose.name() + ":" + Tokens.sha256Hex(email);
    }
}
