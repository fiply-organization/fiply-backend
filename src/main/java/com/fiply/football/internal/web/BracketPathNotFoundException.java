package com.fiply.football.internal.web;

public class BracketPathNotFoundException extends RuntimeException {

    public BracketPathNotFoundException(long leagueApiId, int seasonYear) {
        super("No bracket path stored for competition " + leagueApiId + " season " + seasonYear);
    }
}
