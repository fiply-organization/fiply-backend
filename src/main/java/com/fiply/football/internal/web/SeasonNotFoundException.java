package com.fiply.football.internal.web;

public class SeasonNotFoundException extends RuntimeException {

    public SeasonNotFoundException(long leagueApiId, int seasonYear) {
        super("Competition " + leagueApiId + " has no season " + seasonYear);
    }
}
