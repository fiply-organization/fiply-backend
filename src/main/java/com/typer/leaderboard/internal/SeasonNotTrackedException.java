package com.typer.leaderboard.internal;

import com.typer.shared.game.CompetitionSeason;

import java.util.UUID;

public class SeasonNotTrackedException extends RuntimeException {

    public SeasonNotTrackedException(UUID groupId, CompetitionSeason season) {
        super("Group " + groupId + " never tracked season " + season.seasonYear() + " of competition "
                + season.leagueApiId());
    }
}
