package com.typer.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Every badge the game knows. Each one is a threshold on one number, so progress "
        + "towards it is always countable and a badge once earned is never taken away.")
public enum Achievement {

    FIRST_BET_SETTLED(AchievementMetric.SETTLED_BETS, 1),
    TEN_BETS_SETTLED(AchievementMetric.SETTLED_BETS, 10),
    HUNDRED_BETS_SETTLED(AchievementMetric.SETTLED_BETS, 100),
    FIVE_HUNDRED_BETS_SETTLED(AchievementMetric.SETTLED_BETS, 500),

    FIRST_EXACT_SCORE(AchievementMetric.EXACT_SCORES, 1),
    TEN_EXACT_SCORES(AchievementMetric.EXACT_SCORES, 10),
    FIFTY_EXACT_SCORES(AchievementMetric.EXACT_SCORES, 50),

    FIRST_SEASON_MARKET(AchievementMetric.SEASON_MARKET_HITS, 1),
    ALL_SIX_SEASON_MARKETS(AchievementMetric.SEASON_MARKET_HITS, 6),

    HUNDRED_POINTS(AchievementMetric.POINTS, 100),
    FIVE_HUNDRED_POINTS(AchievementMetric.POINTS, 500),
    THOUSAND_POINTS(AchievementMetric.POINTS, 1000);

    private final AchievementMetric metric;
    private final long target;

    Achievement(AchievementMetric metric, long target) {
        this.metric = metric;
        this.target = target;
    }

    public AchievementMetric metric() {
        return metric;
    }

    public long target() {
        return target;
    }

    public boolean earnedBy(PlayerRecord record) {
        return record.of(metric) >= target;
    }

    public long progressOf(PlayerRecord record) {
        return Math.min(record.of(metric), target);
    }
}
