package com.fiply.shared;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Stream;

public enum StatsGrain {
    DAY("day"),
    HOUR("hour");

    public static final int MAX_HOUR_DAYS = 7;

    private final String unit;

    StatsGrain(String unit) {
        this.unit = unit;
    }

    public String unit() {
        return unit;
    }

    public StatsGrain within(StatsRange range) {
        return this == HOUR && range.days().size() > MAX_HOUR_DAYS ? DAY : this;
    }

    public List<LocalDateTime> slots(StatsRange range, ZoneId zone, Instant now) {
        if (this == DAY) {
            return range.days().stream().map(LocalDate::atStartOfDay).toList();
        }
        Instant start = range.from().atStartOfDay(zone).toInstant();
        Instant end = range.endExclusive().atStartOfDay(zone).toInstant();
        return Stream.iterate(start, at -> at.isBefore(end) && at.isBefore(now), at -> at.plus(1, ChronoUnit.HOURS))
                .map(at -> LocalDateTime.ofInstant(at, zone).truncatedTo(ChronoUnit.HOURS))
                .distinct()
                .toList();
    }
}
