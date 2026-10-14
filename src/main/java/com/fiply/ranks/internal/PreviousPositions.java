package com.fiply.ranks.internal;

import com.fiply.ranks.internal.domain.PlayerRankSeasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class PreviousPositions {

    private static final String PREFIX = "ranks:previous:";
    private static final String READY = "ready";
    private static final Duration LIFETIME = Duration.ofHours(26);

    private final StringRedisTemplate redis;
    private final PlayerRankSeasonRepository playerSeasons;

    Map<UUID, Integer> ofEveryone(String sport, String seasonKey, LocalDate today, int minTier, int maxTier,
                                  Collection<UUID> pageUsers) {
        String key = PREFIX + sport + ":" + seasonKey + ":" + today + ":" + minTier + ":" + maxTier + ":"
                + generation(sport);
        List<Object> fields = new ArrayList<>(pageUsers.size() + 1);
        fields.add(READY);
        pageUsers.forEach(user -> fields.add(user.toString()));
        List<Object> stored = redis.opsForHash().multiGet(key, fields);
        if (stored.getFirst() == null) {
            Map<String, String> everyone = rebuild(key, sport, seasonKey, today, minTier, maxTier);
            stored = fields.stream().<Object>map(everyone::get).toList();
        }
        Map<UUID, Integer> positions = new HashMap<>();
        int index = 1;
        for (UUID user : pageUsers) {
            Object position = stored.get(index++);
            if (position != null) {
                positions.put(user, Integer.valueOf(position.toString()));
            }
        }
        return positions;
    }

    void forgetAfterCommit(String sport) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            forget(sport);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                forget(sport);
            }
        });
    }

    private Map<String, String> rebuild(String key, String sport, String seasonKey, LocalDate today, int minTier,
                                        int maxTier) {
        Map<String, String> everyone = new HashMap<>();
        everyone.put(READY, "1");
        for (PlayerRankSeasonRepository.PreviousPosition row : playerSeasons.previousPositionsOfEveryone(sport,
                seasonKey, today, minTier, maxTier)) {
            everyone.put(row.getUserId(), String.valueOf(row.getPosition()));
        }
        String pending = key + ":" + UUID.randomUUID();
        redis.opsForHash().putAll(pending, everyone);
        redis.expire(pending, LIFETIME);
        redis.rename(pending, key);
        return everyone;
    }

    private void forget(String sport) {
        redis.opsForValue().increment(generationKey(sport));
    }

    private String generation(String sport) {
        String generation = redis.opsForValue().get(generationKey(sport));
        return generation == null ? "0" : generation;
    }

    private static String generationKey(String sport) {
        return PREFIX + sport + ":generation";
    }
}
