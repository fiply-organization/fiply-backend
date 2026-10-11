package com.fiply.ranks.internal;

import java.time.LocalDate;

record RankSeason(Kind kind, int year, LocalDate startsOn, LocalDate endsExclusive) {

    enum Kind {
        AUTUMN,
        SPRING
    }

    String key() {
        return year + "-" + kind.name();
    }

    LocalDate lastDay() {
        return endsExclusive.minusDays(1);
    }

    boolean contains(LocalDate day) {
        return !day.isBefore(startsOn) && day.isBefore(endsExclusive);
    }
}
