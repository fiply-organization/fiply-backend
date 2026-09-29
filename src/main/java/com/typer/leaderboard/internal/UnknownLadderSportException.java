package com.typer.leaderboard.internal;

public class UnknownLadderSportException extends RuntimeException {

    public UnknownLadderSportException(String sport) {
        super("Unknown sport: " + sport);
    }
}
