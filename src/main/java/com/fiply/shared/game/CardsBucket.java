package com.fiply.shared.game;

import java.util.Arrays;
import java.util.List;

public enum CardsBucket {
    ZERO_TO_ONE(0, 1),
    TWO_TO_FOUR(2, 4),
    FIVE_OR_MORE(5, Integer.MAX_VALUE),
    NONE(0, 0),
    ONE_TO_FOUR(1, 4);

    private final int min;
    private final int max;

    CardsBucket(int min, int max) {
        this.min = min;
        this.max = max;
    }

    public boolean covers(int totalCards) {
        return totalCards >= min && totalCards <= max;
    }

    public boolean isLegacy() {
        return this == NONE || this == ONE_TO_FOUR;
    }

    public static List<CardsBucket> covering(int totalCards) {
        return Arrays.stream(values()).filter(bucket -> bucket.covers(totalCards)).toList();
    }
}
