package com.typer.shared.game;

public enum SeasonMarketType {

    COMPETITION_WINNER(Candidate.TEAM),
    RUNNER_UP(Candidate.TEAM),
    WORST_RELEGATED(Candidate.TEAM),
    LEAGUE_PHASE_WINNER(Candidate.TEAM),
    LEAGUE_PHASE_LAST(Candidate.TEAM),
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

    public enum Candidate {
        TEAM, PLAYER
    }
}
