package com.typer.achievements.internal;

import com.typer.achievements.internal.domain.UnlockedAchievementRepository;
import com.typer.achievements.internal.port.CurrentUserPort;
import com.typer.achievements.internal.port.PlayerRecordPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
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
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public void unlockEarned(UUID userId) {
        PlayerRecord record = playerRecordPort.of(userId);
        Map<Achievement, OffsetDateTime> unlocked = unlockedOf(userId);
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Achievement> earned = Arrays.stream(Achievement.values())
                .filter(achievement -> !unlocked.containsKey(achievement))
                .filter(achievement -> achievement.earnedBy(record))
                .filter(achievement -> unlock(userId, achievement, now))
                .toList();
        if (!earned.isEmpty()) {
            eventPublisher.publishEvent(new AchievementsUnlocked(userId, earned));
        }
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
        repository.deleteByUserId(userId);
    }

    private boolean unlock(UUID userId, Achievement achievement, OffsetDateTime now) {
        if (repository.unlock(UUID.randomUUID(), userId, achievement.name(), now) == 0) {
            return false;
        }
        log.info("Player {} unlocked {}", userId, achievement);
        return true;
    }

    private Map<Achievement, OffsetDateTime> unlockedOf(UUID userId) {
        Map<Achievement, OffsetDateTime> unlocked = new EnumMap<>(Achievement.class);
        repository.findBadgesOf(userId).forEach(badge -> unlocked.put(badge.code(), badge.unlockedAt()));
        return unlocked;
    }
}
