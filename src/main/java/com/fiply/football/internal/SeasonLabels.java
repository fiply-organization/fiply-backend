package com.fiply.football.internal;

import com.fiply.football.internal.domain.Season;

final class SeasonLabels {

    private SeasonLabels() {
    }

    static String of(Season season) {
        if (season == null || season.getYear() == null) {
            return null;
        }
        int year = season.getYear();
        if (startsInItsYearAndEndsInTheNext(season)) {
            return crossYearLabel(year);
        }
        return String.valueOf(year);
    }

    private static String crossYearLabel(int firstYear) {
        return "%02d/%02d".formatted(firstYear % 100, (firstYear + 1) % 100);
    }

    private static boolean startsInItsYearAndEndsInTheNext(Season season) {
        return season.getStartDate() != null
                && season.getEndDate() != null
                && season.getStartDate().getYear() == season.getYear()
                && season.getEndDate().getYear() > season.getYear();
    }
}
