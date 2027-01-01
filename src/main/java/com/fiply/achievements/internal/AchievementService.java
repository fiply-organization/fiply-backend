package com.fiply.achievements.internal;

import com.fiply.achievements.internal.PlayerAchievementsView.PlayerAchievement;
import com.fiply.achievements.internal.domain.PlayerAchievementLevel;
import com.fiply.achievements.internal.domain.PlayerAchievementLevelRepository;
import com.fiply.achievements.internal.port.CurrentUserPort;
import com.fiply.achievements.internal.port.PlayerRecordPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AchievementService {

    private final PlayerAchievementLevelRepository repository;
    private final PlayerRecordPort playerRecordPort;
    private final CurrentUserPort currentUserPort;
    private final AchievementProperties properties;
    private final Clock clock;

    @Transactional
    public void awardEarned(UUID userId) {
        repository.lockPlayer(userId);
        if (!playerRecordPort.isActive(userId)) {
            repository.deleteByUserId(userId);
            return;
        }
        PlayerRecord record = playerRecordPort.of(userId);
        Map<AchievementKey, List<PlayerAchievementLevel>> earned = earnedOf(userId);
        for (AchievementKey key : AchievementKey.values()) {
            for (int level = levelIn(earned, key) + 1; level <= levelReached(key, record); level++) {
                award(userId, key, level);
            }
        }
    }

    @Transactional
    public AchievementsView mine() {
        UUID userId = currentUserPort.currentUserId();
        PlayerRecord record = playerRecordPort.of(userId);
        Map<AchievementKey, List<PlayerAchievementLevel>> earned = upToDate(userId, record);
        return new AchievementsView(Arrays.stream(AchievementKey.values())
                .map(key -> view(key, record, earned.getOrDefault(key, List.of())))
                .toList());
    }

    @Transactional
    public PlayerAchievementsView of(UUID userId) {
        if (!playerRecordPort.isActive(userId)) {
            throw new PlayerNotVisibleException(userId);
        }
        return new PlayerAchievementsView(earnedAchievements(upToDate(userId, playerRecordPort.of(userId))));
    }

    @Transactional(readOnly = true)
    public List<PlayerAchievement> storedOf(UUID userId) {
        return earnedAchievements(earnedOf(userId));
    }

    @Transactional
    public void markSeen(Collection<AchievementSeen> seen) {
        UUID userId = currentUserPort.currentUserId();
        OffsetDateTime now = OffsetDateTime.now(clock);
        for (AchievementKey key : AchievementKey.values()) {
            seen.stream()
                    .filter(item -> key.name().equals(item.key()))
                    .mapToInt(AchievementSeen::level)
                    .max()
                    .ifPresent(level -> repository.markSeen(userId, key, level, now));
        }
    }

    @Transactional
    public void forget(UUID userId) {
        repository.lockPlayer(userId);
        repository.deleteByUserId(userId);
        repository.deleteRetiredAchievements(userId);
    }

    private Map<AchievementKey, List<PlayerAchievementLevel>> upToDate(UUID userId, PlayerRecord record) {
        Map<AchievementKey, List<PlayerAchievementLevel>> earned = earnedOf(userId);
        boolean behind = Arrays.stream(AchievementKey.values())
                .anyMatch(key -> levelReached(key, record) > levelIn(earned, key));
        if (!behind) {
            return earned;
        }
        awardEarned(userId);
        return earnedOf(userId);
    }

    private void award(UUID userId, AchievementKey key, int level) {
        if (repository.earn(UUID.randomUUID(), userId, key.name(), level, OffsetDateTime.now(clock)) > 0) {
            log.info("Player {} earned level {} of {}", userId, level, key);
        }
    }

    private int levelReached(AchievementKey key, PlayerRecord record) {
        return (int) properties.of(key).stream().filter(threshold -> record.of(key) >= threshold).count();
    }

    private static int levelIn(Map<AchievementKey, List<PlayerAchievementLevel>> earned, AchievementKey key) {
        return earned.getOrDefault(key, List.of()).size();
    }

    private Map<AchievementKey, List<PlayerAchievementLevel>> earnedOf(UUID userId) {
        return repository.findByUserIdOrderByLevel(userId).stream()
                .filter(level -> level.getLevel() <= properties.of(level.getKey()).size())
                .collect(Collectors.groupingBy(PlayerAchievementLevel::getKey));
    }

    private AchievementView view(AchievementKey key, PlayerRecord record, List<PlayerAchievementLevel> earned) {
        List<Integer> thresholds = properties.of(key);
        List<AchievementLevel> levels = new ArrayList<>();
        for (int index = 0; index < thresholds.size(); index++) {
            levels.add(new AchievementLevel(thresholds.get(index),
                    index < earned.size() ? earned.get(index).getEarnedAt() : null));
        }
        int seenLevel = (int) earned.stream().filter(level -> level.getSeenAt() != null).count();
        return new AchievementView(key, key.sport(), Math.toIntExact(record.of(key)), earned.size(), seenLevel, levels);
    }

    private List<PlayerAchievement> earnedAchievements(Map<AchievementKey, List<PlayerAchievementLevel>> earned) {
        return Arrays.stream(AchievementKey.values())
                .filter(earned::containsKey)
                .map(key -> new PlayerAchievement(key, key.sport(), earned.get(key).size(), earned.get(key).stream()
                        .map(level -> new PlayerAchievementsView.PlayerAchievementLevel(
                                properties.of(key).get(level.getLevel() - 1), level.getEarnedAt()))
                        .toList()))
                .toList();
    }
}
