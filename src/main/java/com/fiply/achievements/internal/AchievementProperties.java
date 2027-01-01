package com.fiply.achievements.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@ConfigurationProperties(prefix = "app.achievements")
public record AchievementProperties(Map<AchievementKey, List<Integer>> thresholds) {

    private static final int MAX_LEVELS = 7;

    public AchievementProperties {
        Map<AchievementKey, List<Integer>> checked = new EnumMap<>(AchievementKey.class);
        for (AchievementKey key : AchievementKey.values()) {
            List<Integer> levels = thresholds == null ? null : thresholds.get(key);
            if (levels == null || levels.isEmpty() || levels.size() > MAX_LEVELS) {
                throw new IllegalStateException(
                        "app.achievements.thresholds needs 1 to " + MAX_LEVELS + " levels for " + key);
            }
            int previous = 0;
            for (int threshold : levels) {
                if (threshold <= previous) {
                    throw new IllegalStateException(
                            "app.achievements.thresholds of " + key + " must be positive and rising");
                }
                previous = threshold;
            }
            checked.put(key, List.copyOf(levels));
        }
        thresholds = checked;
    }

    public List<Integer> of(AchievementKey key) {
        return thresholds.get(key);
    }
}
