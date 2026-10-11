package com.fiply.ranks.internal;

public class UnknownRankSportException extends RuntimeException {

    public UnknownRankSportException(String sport) {
        super("No rank ladder for sport " + sport);
    }
}
