package com.typer.shared.game;

public enum SeasonMarketType {

    COMPETITION_WINNER(Candidate.TEAM),
    WORST_RELEGATED(Candidate.TEAM),
    TOP_SCORER(Candidate.PLAYER),
    TOP_ASSISTS(Candidate.PLAYER),
    MOST_CLEAN_SHEETS_GK(Candidate.PLAYER),
    MOST_CLEAN_SHEETS_DEF(Candidate.PLAYER);

    private final Candidate candidate;

    SeasonMarketType(Candidate candidate) {
        this.candidate = candidate;
    }

    public Candidate candidate() {
        return candidate;
    }

    public boolean resolvedFromStandings() {
        return candidate == Candidate.TEAM;
    }

    public enum Candidate {
        TEAM, PLAYER
    }
}
