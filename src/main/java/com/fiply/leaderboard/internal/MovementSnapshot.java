package com.fiply.leaderboard.internal;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

@Component
@RequiredArgsConstructor
class MovementSnapshot {

    private static final String TAKEN_AT_KEY = "leaderboard:global:previous:at";

    private final StringRedisTemplate redis;

    void take(Instant takenAt) {
        redis.opsForValue().set(TAKEN_AT_KEY, String.valueOf(takenAt.toEpochMilli()));
    }

    Optional<Instant> takenAt() {
        String stamp = redis.opsForValue().get(TAKEN_AT_KEY);
        return stamp == null ? Optional.empty() : Optional.of(Instant.ofEpochMilli(Long.parseLong(stamp)));
    }
}
