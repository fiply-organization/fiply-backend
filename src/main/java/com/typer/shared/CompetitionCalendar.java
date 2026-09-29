package com.typer.shared;

import com.typer.shared.game.CompetitionSeason;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface CompetitionCalendar {

    Optional<CompetitionSeason> currentSeason(long leagueApiId);

    Map<CompetitionSeason, SeasonFacts> facts(Collection<CompetitionSeason> seasons);

    List<SeasonSpan> spansOverlapping(Collection<Long> leagueApiIds, LocalDate from, LocalDate to);

    enum Phase {
        UPCOMING,
        IN_PLAY,
        FINISHED
    }

    record SeasonFacts(Phase phase, String label) {
    }

    record SeasonSpan(long leagueApiId, int seasonYear, LocalDate startsOn, LocalDate lastDay) {
    }
}
