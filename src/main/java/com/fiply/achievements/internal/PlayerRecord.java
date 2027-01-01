package com.fiply.achievements.internal;

public record PlayerRecord(long scorers, long exactScores, long assists, long cards, long matches) {

    public long of(AchievementKey key) {
        return switch (key) {
            case SCORERS -> scorers;
            case EXACT_SCORES -> exactScores;
            case ASSISTS -> assists;
            case CARDS -> cards;
            case MATCHES -> matches;
        };
    }
}
