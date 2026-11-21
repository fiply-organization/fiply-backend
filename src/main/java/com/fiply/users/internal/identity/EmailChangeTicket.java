package com.fiply.users.internal.identity;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class EmailChangeTicket {

    private static final String KEY_PREFIX = "auth:emailchange:";
    private static final Duration FALLBACK_TTL = Duration.ofMinutes(30);

    private final StringRedisTemplate redis;
    private final AuthProperties properties;

    public void grant(UUID userId, UUID sessionId) {
        redis.opsForValue().set(key(userId), sessionId.toString(), ttl());
    }

    public Optional<UUID> grantedSession(UUID userId) {
        try {
            return Optional.ofNullable(redis.opsForValue().get(key(userId))).map(UUID::fromString);
        } catch (RuntimeException e) {
            log.warn("Email change ticket lookup failed, refusing the change (fail-closed): {}", e.getMessage());
            return Optional.empty();
        }
    }

    public void revoke(UUID userId) {
        redis.delete(key(userId));
    }

    private Duration ttl() {
        Duration configured = properties.emailChangeTtl();
        return configured == null || configured.isZero() || configured.isNegative() ? FALLBACK_TTL : configured;
    }

    private static String key(UUID userId) {
        return KEY_PREFIX + userId;
    }
}
