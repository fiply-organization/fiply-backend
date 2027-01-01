package com.fiply.achievements.internal;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class AchievementPropertiesTest {

    private static Map<AchievementKey, List<Integer>> withScorers(List<Integer> scorers) {
        Map<AchievementKey, List<Integer>> thresholds = new EnumMap<>(AchievementKey.class);
        for (AchievementKey key : AchievementKey.values()) {
            thresholds.put(key, List.of(1, 2));
        }
        thresholds.put(AchievementKey.SCORERS, scorers);
        return thresholds;
    }

    @Test
    void brokenThresholdsStopTheApplicationFromStarting() {
        for (List<Integer> broken : List.of(List.<Integer>of(), List.of(0, 5), List.of(5, 5), List.of(9, 5),
                List.of(1, 2, 3, 4, 5, 6, 7, 8))) {
            assertThatIllegalStateException().as("%s", broken)
                    .isThrownBy(() -> new AchievementProperties(withScorers(broken)))
                    .withMessageContaining("SCORERS");
        }
        assertThatIllegalStateException().isThrownBy(() -> new AchievementProperties(null));
    }
}
