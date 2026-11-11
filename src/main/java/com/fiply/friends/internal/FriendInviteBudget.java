package com.fiply.friends.internal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
class FriendInviteBudget {

    static final int DAILY_INVITES = 20;
    private static final String KEY_PREFIX = "friends:invites:";
    private static final Duration KEPT_FOR = Duration.ofHours(25);

    private static final RedisScript<Long> COUNT_IN_DAY = new DefaultRedisScript<>("""
            local used = redis.call('INCR', KEYS[1])
            if used == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return used
            """, Long.class);

    private final StringRedisTemplate redis;
    private final Clock clock;

    void spendOne(UUID inviterId) {
        OffsetDateTime now = OffsetDateTime.now(clock.withZone(ZoneOffset.UTC));
        Long used;
        try {
            used = redis.execute(COUNT_IN_DAY, List.of(KEY_PREFIX + inviterId + ":" + now.toLocalDate()),
                    String.valueOf(KEPT_FOR.toMillis()));
        } catch (RuntimeException e) {
            log.warn("Friend invite budget unavailable, letting the invitation through (fail-open): {}",
                    e.getMessage());
            return;
        }
        if (used != null && used > DAILY_INVITES) {
            LocalDate tomorrow = now.toLocalDate().plusDays(1);
            throw new FriendInviteLimitException(DAILY_INVITES,
                    Duration.between(now, tomorrow.atStartOfDay().atOffset(ZoneOffset.UTC)));
        }
    }
}
