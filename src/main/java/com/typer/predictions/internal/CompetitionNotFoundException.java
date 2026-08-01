package com.typer.predictions.internal;

public class CompetitionNotFoundException extends RuntimeException {

    public CompetitionNotFoundException(long leagueApiId) {
        super("Competition " + leagueApiId + " has no current season");
    }
}
