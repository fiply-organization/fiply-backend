package com.fiply.achievements.internal;

public record PlayerRecord(long settledBets, long exactScores, long seasonMarketHits, long points) {

    public long of(AchievementMetric metric) {
        return switch (metric) {
            case SETTLED_BETS -> settledBets;
            case EXACT_SCORES -> exactScores;
            case SEASON_MARKET_HITS -> seasonMarketHits;
            case POINTS -> points;
        };
    }
}
