package com.typer.shared;

import com.typer.shared.game.CompetitionSeason;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;

public interface CompetitionCalendar {

    Optional<CompetitionSeason> currentSeason(long leagueApiId);

    Map<CompetitionSeason, SeasonFacts> facts(Collection<CompetitionSeason> seasons);

    enum Phase {
        UPCOMING,
        IN_PLAY,
        FINISHED
    }

    record SeasonFacts(Phase phase, String label) {
    }
}
