package com.typer.football.internal;

import com.typer.football.internal.domain.Season;

import java.time.Month;

final class SeasonLabels {

    private SeasonLabels() {
    }

    static String of(Season season) {
        if (season == null || season.getYear() == null) {
            return null;
        }
        int year = season.getYear();
        if (spansTwoCalendarYears(season)) {
            return crossYearLabel(year);
        }
        if (isSummerTournament(season)) {
            return crossYearLabel(year - 1);
        }
        return String.valueOf(year);
    }

    private static String crossYearLabel(int firstYear) {
        return "%02d/%02d".formatted(firstYear % 100, (firstYear + 1) % 100);
    }

    private static boolean spansTwoCalendarYears(Season season) {
        return season.getStartDate() != null
                && season.getEndDate() != null
                && season.getStartDate().getYear() != season.getEndDate().getYear();
    }

    private static boolean isSummerTournament(Season season) {
        return season.getStartDate() != null
                && season.getEndDate() != null
                && season.getStartDate().getMonthValue() >= Month.MAY.getValue()
                && season.getEndDate().getMonthValue() <= Month.AUGUST.getValue();
    }
}
