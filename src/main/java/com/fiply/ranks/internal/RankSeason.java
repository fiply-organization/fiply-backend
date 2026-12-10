package com.fiply.ranks.internal;

import java.time.LocalDate;

record RankSeason(Kind kind, int year, LocalDate startsOn, LocalDate endsExclusive) {

    enum Kind {
        AUTUMN(2),
        SPRING(1);

        private final int act;

        Kind(int act) {
            this.act = act;
        }
    }

    String key() {
        return year + "-" + kind.name();
    }

    int act() {
        return kind.act;
    }

    boolean hasActs() {
        return year >= RankCalendar.FIRST_YEAR_OF_ACTS;
    }

    boolean opensTheYear() {
        return kind == Kind.SPRING;
    }

    LocalDate lastDay() {
        return endsExclusive.minusDays(1);
    }

    boolean contains(LocalDate day) {
        return !day.isBefore(startsOn) && day.isBefore(endsExclusive);
    }
}
