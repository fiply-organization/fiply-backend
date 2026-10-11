package com.fiply.leaderboard.internal;

public class InvalidSeasonFilterException extends RuntimeException {

    public InvalidSeasonFilterException() {
        super("A season is chosen with both leagueApiId and season, and only inside a group");
    }
}
