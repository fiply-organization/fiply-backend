package com.fiply.users.internal;

import com.fiply.users.internal.identity.Tokens;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class AccountExportLinks {

    private static final String LINK_PREFIX = "account:export:link:";
    private static final String COOLDOWN_PREFIX = "account:export:cooldown:";

    private final StringRedisTemplate redis;
    private final AccountExportProperties properties;

    Optional<Duration> startCooldown(UUID userId) {
        Boolean started = redis.opsForValue().setIfAbsent(cooldownKey(userId), "1", properties.cooldown());
        if (Boolean.TRUE.equals(started)) {
            return Optional.empty();
        }
        Long remaining = redis.getExpire(cooldownKey(userId));
        return Optional.of(remaining == null || remaining <= 0
                ? properties.cooldown()
                : Duration.ofSeconds(remaining));
    }

    void cancelCooldown(UUID userId) {
        redis.delete(cooldownKey(userId));
    }

    String issue(UUID userId) {
        String token = Tokens.random();
        redis.opsForValue().set(linkKey(token), userId.toString(), properties.linkTtl());
        return token;
    }

    void revoke(String token) {
        redis.delete(linkKey(token));
    }

    Optional<UUID> resolve(String token) {
        String userId = redis.opsForValue().get(linkKey(token));
        return Optional.ofNullable(userId).map(UUID::fromString);
    }

    private static String linkKey(String token) {
        return LINK_PREFIX + Tokens.sha256Hex(token);
    }

    private static String cooldownKey(UUID userId) {
        return COOLDOWN_PREFIX + userId;
    }
}
