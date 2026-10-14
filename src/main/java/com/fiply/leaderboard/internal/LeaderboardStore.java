package com.fiply.leaderboard.internal;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class LeaderboardStore {

    private static final String SCORES_KEY = "leaderboard:global";
    private static final String STAMPS_KEY = "leaderboard:calculated-at";
    private static final String PREVIOUS_KEY = "leaderboard:global:previous";
    private static final String PREVIOUS_AT_KEY = "leaderboard:global:previous:at";

    private static final RedisScript<Long> RECORD_IF_NEWER = new DefaultRedisScript<>("""
            local previous = redis.call('HGET', KEYS[2], ARGV[1])
            if previous and tonumber(previous) >= tonumber(ARGV[3]) then
              return 0
            end
            redis.call('ZADD', KEYS[1], ARGV[2], ARGV[1])
            redis.call('HSET', KEYS[2], ARGV[1], ARGV[3])
            return 1
            """, Long.class);

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static final RedisScript<List<Long>> PLACES_IN = new DefaultRedisScript<>("""
            local ahead = {}
            for index, member in ipairs(ARGV) do
              local score = redis.call('ZSCORE', KEYS[1], member)
              if score then
                ahead[index] = redis.call('ZCOUNT', KEYS[1], '(' .. score, '+inf')
              else
                ahead[index] = -1
              end
            end
            return ahead
            """, (Class) List.class);

    private final StringRedisTemplate redis;

    boolean record(UUID userId, int totalPoints, Instant calculatedAt) {
        Long applied = redis.execute(
                RECORD_IF_NEWER,
                List.of(SCORES_KEY, STAMPS_KEY),
                userId.toString(),
                String.valueOf(totalPoints),
                String.valueOf(calculatedAt.toEpochMilli()));
        return applied != null && applied == 1L;
    }

    List<Entry> topScores(long offset, int limit) {
        Set<ZSetOperations.TypedTuple<String>> page =
                redis.opsForZSet().reverseRangeWithScores(SCORES_KEY, offset, offset + limit - 1L);
        if (page == null) {
            return List.of();
        }
        List<Entry> entries = new ArrayList<>(page.size());
        for (ZSetOperations.TypedTuple<String> tuple : page) {
            if (tuple.getValue() != null) {
                entries.add(new Entry(UUID.fromString(tuple.getValue()), points(tuple.getScore())));
            }
        }
        return entries;
    }

    void forget(UUID userId) {
        String member = userId.toString();
        redis.opsForZSet().remove(SCORES_KEY, member);
        redis.opsForZSet().remove(PREVIOUS_KEY, member);
        redis.opsForHash().delete(STAMPS_KEY, member);
    }

    void snapshotPositions(Instant takenAt) {
        redis.copy(SCORES_KEY, PREVIOUS_KEY, true);
        redis.opsForValue().set(PREVIOUS_AT_KEY, String.valueOf(takenAt.toEpochMilli()));
    }

    Optional<Instant> snapshotTakenAt() {
        String stamp = redis.opsForValue().get(PREVIOUS_AT_KEY);
        return stamp == null ? Optional.empty() : Optional.of(Instant.ofEpochMilli(Long.parseLong(stamp)));
    }

    int placeFor(int points) {
        return placeIn(SCORES_KEY, points);
    }

    Map<UUID, Integer> previousPlacesOf(List<UUID> userIds) {
        Map<UUID, Integer> places = new HashMap<>();
        if (userIds.isEmpty()) {
            return places;
        }
        List<Long> ahead = redis.execute(PLACES_IN, List.of(PREVIOUS_KEY),
                userIds.stream().map(UUID::toString).toArray());
        for (int index = 0; ahead != null && index < Math.min(ahead.size(), userIds.size()); index++) {
            if (ahead.get(index) >= 0) {
                places.put(userIds.get(index), ahead.get(index).intValue() + 1);
            }
        }
        return places;
    }

    private int placeIn(String key, int points) {
        Long ahead = redis.opsForZSet().count(key, points + 0.5, Double.POSITIVE_INFINITY);
        return (ahead == null ? 0 : ahead.intValue()) + 1;
    }

    Map<UUID, Integer> previousScoresOf(Collection<UUID> userIds) {
        Map<UUID, Integer> scores = new HashMap<>();
        scoresIn(PREVIOUS_KEY, userIds).forEach((userId, score) -> {
            if (score != null) {
                scores.put(userId, points(score));
            }
        });
        return scores;
    }

    Long positionOf(UUID userId) {
        return redis.opsForZSet().reverseRank(SCORES_KEY, userId.toString());
    }

    long totalRanked() {
        Long size = redis.opsForZSet().zCard(SCORES_KEY);
        return size == null ? 0L : size;
    }

    Map<UUID, Integer> scoresOf(Collection<UUID> userIds) {
        Map<UUID, Integer> scores = new HashMap<>();
        scoresIn(SCORES_KEY, userIds).forEach((userId, score) -> scores.put(userId, points(score)));
        return scores;
    }

    private Map<UUID, Double> scoresIn(String key, Collection<UUID> userIds) {
        Map<UUID, Double> scores = new HashMap<>();
        if (userIds.isEmpty()) {
            return scores;
        }
        List<UUID> ordered = List.copyOf(userIds);
        List<Double> found = redis.opsForZSet().score(key, ordered.stream().map(UUID::toString).toArray());
        for (int index = 0; index < ordered.size(); index++) {
            scores.put(ordered.get(index), found == null || index >= found.size() ? null : found.get(index));
        }
        return scores;
    }

    private static int points(Double score) {
        return score == null ? 0 : (int) Math.round(score);
    }

    record Entry(UUID userId, int points) {
    }
}
