package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "What is counted. SCORERS: scorers hit. EXACT_SCORES: exact scores hit. ASSISTS: assisting "
        + "players hit. CARDS: cards bets hit. MATCHES: matches with at least one settled bet. A correct 'no scorer' "
        + "or 'no assist' pick never counts as a hit player. More keys come later")
public enum AchievementKey {

    SCORERS("football"),
    EXACT_SCORES("football"),
    ASSISTS("football"),
    CARDS("football"),
    MATCHES(null);

    private final @Nullable String sport;

    AchievementKey(@Nullable String sport) {
        this.sport = sport;
    }

    public @Nullable String sport() {
        return sport;
    }
}
