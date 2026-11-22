package com.fiply.petitions.internal;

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
class PetitionMailBudget {

    private static final String HOUR_KEY = "petitions:mails:hour";
    private static final String DAY_KEY = "petitions:mails:day";
    private static final Duration HOUR = Duration.ofHours(1);
    private static final Duration DAY = Duration.ofDays(1);

    private static final RedisScript<Long> SPEND = new DefaultRedisScript<>("""
            for i = 1, #KEYS do
              local used = tonumber(redis.call('GET', KEYS[i]) or '0')
              if used >= tonumber(ARGV[i * 2]) then
                return redis.call('PTTL', KEYS[i])
              end
            end
            for i = 1, #KEYS do
              if redis.call('INCR', KEYS[i]) == 1 then
                redis.call('PEXPIRE', KEYS[i], ARGV[i * 2 - 1])
              end
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;
    private final PetitionProperties properties;

    void spendOne() {
        long blockedForMillis;
        try {
            Long blocked = redis.execute(SPEND, List.of(HOUR_KEY, DAY_KEY),
                    String.valueOf(HOUR.toMillis()), String.valueOf(properties.mailsPerHour()),
                    String.valueOf(DAY.toMillis()), String.valueOf(properties.mailsPerDay()));
            blockedForMillis = blocked == null ? 0 : blocked;
        } catch (RuntimeException e) {
            log.warn("Petition mail budget check failed, allowing the signature (fail-open): {}", e.getMessage());
            return;
        }
        if (blockedForMillis != 0) {
            log.warn("Petition mail budget spent ({} an hour, {} a day), refusing signatures for {} ms",
                    properties.mailsPerHour(), properties.mailsPerDay(), blockedForMillis);
            throw new PetitionMailBudgetSpentException(Duration.ofMillis(Math.max(blockedForMillis, 1000)));
        }
    }
}
