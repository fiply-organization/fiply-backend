package com.fiply.users.internal.identity;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
class EmailCodeSendBudget {

    private static final String KEY_PREFIX = "auth:codesends:";
    private static final String SPACING_KEY_PREFIX = "auth:codespacing:";

    private static final RedisScript<Long> SPEND_IN_WINDOW = new DefaultRedisScript<>("""
            local waiting = redis.call('PTTL', KEYS[2])
            if waiting > 0 then
              return waiting
            end
            local used = redis.call('INCR', KEYS[1])
            if used == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            if used > tonumber(ARGV[2]) then
              return redis.call('PTTL', KEYS[1])
            end
            if tonumber(ARGV[3]) > 0 then
              redis.call('SET', KEYS[2], '1', 'PX', ARGV[3])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final AuthProperties properties;

    void spendOne(String email, EmailCodePurpose purpose) {
        AuthProperties.CodeSends limit = properties.codeSends();
        if (limit == null || limit.max() <= 0) {
            return;
        }
        long blockedForMillis = blockedForMillis(email, purpose, limit);
        if (blockedForMillis > 0) {
            throw new TooManyCodeRequestsException(Duration.ofMillis(blockedForMillis));
        }
    }

    private long blockedForMillis(String email, EmailCodePurpose purpose, AuthProperties.CodeSends limit) {
        try {
            Long blocked = redis.execute(SPEND_IN_WINDOW, List.of(key(email, purpose), spacingKey(email, purpose)),
                    String.valueOf(limit.window().toMillis()), String.valueOf(limit.max()),
                    String.valueOf(limit.spacing() == null ? 0 : limit.spacing().toMillis()));
            return blocked == null ? 0 : blocked;
        } catch (RuntimeException e) {
            log.warn("Email code send budget check failed, allowing request (fail-open): {}", e.getMessage());
            return 0;
        }
    }

    private static String key(String email, EmailCodePurpose purpose) {
        return KEY_PREFIX + purpose.name() + ":" + Tokens.sha256Hex(email);
    }

    private static String spacingKey(String email, EmailCodePurpose purpose) {
        return SPACING_KEY_PREFIX + purpose.name() + ":" + Tokens.sha256Hex(email);
    }
}
