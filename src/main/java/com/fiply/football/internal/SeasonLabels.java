package com.fiply.football.internal;

import com.fiply.football.internal.domain.Season;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Month;
import java.util.Set;

@Component
class SeasonLabels {

    private final Set<Long> nationalTeamTournamentApiIds;

    SeasonLabels(@Value("${app.football.national-team-tournament-ids:}") Set<Long> nationalTeamTournamentApiIds) {
        this.nationalTeamTournamentApiIds = Set.copyOf(nationalTeamTournamentApiIds);
    }

    boolean isNationalTeamTournament(long leagueApiId) {
        return nationalTeamTournamentApiIds.contains(leagueApiId);
    }

    String of(Season season) {
        if (season == null || season.getYear() == null) {
            return null;
        }
        int year = season.getYear();
        if (spansTwoYears(season)) {
            return crossYearLabel(year);
        }
        return String.valueOf(year);
    }

    private static String crossYearLabel(int firstYear) {
        return "%02d/%02d".formatted(firstYear % 100, (firstYear + 1) % 100);
    }

    private boolean spansTwoYears(Season season) {
        if (season.getStartDate() == null || season.getEndDate() == null
                || season.getStartDate().getYear() != season.getYear()) {
            return false;
        }
        if (season.getEndDate().getYear() > season.getYear()) {
            return true;
        }
        return startsInSecondHalfOfYear(season) && !isNationalTeamTournament(season.getLeague().getApiId());
    }

    private static boolean startsInSecondHalfOfYear(Season season) {
        return season.getStartDate().getMonth().compareTo(Month.JULY) >= 0;
    }
}
