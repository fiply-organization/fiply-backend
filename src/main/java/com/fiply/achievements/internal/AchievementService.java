package com.fiply.achievements.internal;

import com.fiply.achievements.internal.domain.UnlockedAchievementRepository;
import com.fiply.achievements.internal.port.CurrentUserPort;
import com.fiply.achievements.internal.port.PlayerRecordPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class AchievementService {

    private final UnlockedAchievementRepository repository;
    private final PlayerRecordPort playerRecordPort;
    private final CurrentUserPort currentUserPort;
    private final Clock clock;

    @Transactional
    public void unlockEarned(UUID userId) {
        repository.lockPlayer(userId);
        if (!playerRecordPort.isActive(userId)) {
            repository.deleteByUserId(userId);
            return;
        }
        PlayerRecord record = playerRecordPort.of(userId);
        Map<Achievement, OffsetDateTime> unlocked = unlockedOf(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        Arrays.stream(Achievement.values())
                .filter(achievement -> !unlocked.containsKey(achievement))
                .filter(achievement -> achievement.earnedBy(record))
                .forEach(achievement -> unlock(userId, achievement, now));
    }

    @Transactional(readOnly = true)
    public List<AchievementView> mine() {
        return of(currentUserPort.currentUserId());
    }

    @Transactional(readOnly = true)
    public List<AchievementView> of(UUID userId) {
        PlayerRecord record = playerRecordPort.of(userId);
        Map<Achievement, OffsetDateTime> unlocked = unlockedOf(userId);
        return Arrays.stream(Achievement.values())
                .map(achievement -> new AchievementView(
                        achievement,
                        unlocked.containsKey(achievement),
                        unlocked.get(achievement),
                        achievement.progressOf(record),
                        achievement.target()))
                .toList();
    }

    @Transactional
    public void forget(UUID userId) {
        repository.lockPlayer(userId);
        repository.deleteByUserId(userId);
    }

    private void unlock(UUID userId, Achievement achievement, OffsetDateTime now) {
        if (repository.unlock(UUID.randomUUID(), userId, achievement.name(), now) > 0) {
            log.info("Player {} unlocked {}", userId, achievement);
        }
    }

    private Map<Achievement, OffsetDateTime> unlockedOf(UUID userId) {
        Map<Achievement, OffsetDateTime> unlocked = new EnumMap<>(Achievement.class);
        repository.findBadgesOf(userId).forEach(badge -> unlocked.put(badge.code(), badge.unlockedAt()));
        return unlocked;
    }
}
