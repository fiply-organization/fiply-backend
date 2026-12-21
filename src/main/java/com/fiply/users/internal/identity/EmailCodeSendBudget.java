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
class EmailCodeSendBudget {

    private static final String KEY_PREFIX = "auth:codesends:";
    private static final String SPACING_KEY_PREFIX = "auth:codespacing:";
    private static final String GLOBAL_KEY = "auth:codesends:all";
    private static final String NEWCOMERS_KEY = "auth:codesends:newcomers";
    private static final Duration GLOBAL_WINDOW = Duration.ofHours(1);

    private static final RedisScript<Long> SPEND_GLOBAL = new DefaultRedisScript<>("""
            local used = redis.call('INCR', KEYS[1])
            if used == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            if used > tonumber(ARGV[2]) then
              return redis.call('PTTL', KEYS[1])
            end
            return 0
            """, Long.class);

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
    private final int globalPerHour;
    private final int newcomersPerHour;

    EmailCodeSendBudget(StringRedisTemplate redis, AuthProperties properties,
                        @Value("${app.auth.code-sends.global-per-hour:1000}") int globalPerHour,
                        @Value("${app.auth.code-sends.newcomers-per-hour:400}") int newcomersPerHour) {
        this.redis = redis;
        this.properties = properties;
        this.globalPerHour = globalPerHour;
        this.newcomersPerHour = newcomersPerHour;
    }

    void spendOne(String email, EmailCodePurpose purpose) {
        spendOne(email, purpose, false);
    }

    boolean spendOne(String email, EmailCodePurpose purpose, boolean newcomer) {
        AuthProperties.CodeSends limit = properties.codeSends();
        if (limit == null || limit.max() <= 0) {
            return true;
        }
        long blockedForMillis = blockedForMillis(email, purpose, limit);
        if (blockedForMillis <= 0 && newcomer && newcomersPoolSpent()) {
            return false;
        }
        if (blockedForMillis <= 0) {
            blockedForMillis = globallyBlockedForMillis();
        }
        if (blockedForMillis > 0) {
            throw new TooManyCodeRequestsException(Duration.ofMillis(blockedForMillis));
        }
        return true;
    }

    private boolean newcomersPoolSpent() {
        if (newcomersPerHour <= 0) {
            return false;
        }
        try {
            Long blocked = redis.execute(SPEND_GLOBAL, List.of(NEWCOMERS_KEY),
                    String.valueOf(GLOBAL_WINDOW.toMillis()), String.valueOf(newcomersPerHour));
            if (blocked != null && blocked > 0) {
                log.warn("Hourly budget of {} codes to addresses without an account spent, withholding them for {} ms",
                        newcomersPerHour, blocked);
                return true;
            }
            return false;
        } catch (RuntimeException e) {
            log.warn("Newcomer email code budget check failed, allowing request (fail-open): {}", e.getMessage());
            return false;
        }
    }

    private long globallyBlockedForMillis() {
        if (globalPerHour <= 0) {
            return 0;
        }
        try {
            Long blocked = redis.execute(SPEND_GLOBAL, List.of(GLOBAL_KEY),
                    String.valueOf(GLOBAL_WINDOW.toMillis()), String.valueOf(globalPerHour));
            if (blocked != null && blocked > 0) {
                log.warn("Global email code budget of {} an hour spent, refusing codes for {} ms",
                        globalPerHour, blocked);
            }
            return blocked == null ? 0 : blocked;
        } catch (RuntimeException e) {
            log.warn("Global email code budget check failed, allowing request (fail-open): {}", e.getMessage());
            return 0;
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
