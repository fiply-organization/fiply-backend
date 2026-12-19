package com.fiply.shared;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class StatsGrainTest {

    private static final ZoneId WARSAW = ZoneId.of("Europe/Warsaw");
    private static final Instant LATER = Instant.parse("2030-01-01T00:00:00Z");

    @Test
    void aDayHasTwentyFourHours_fromLocalMidnight() {
        LocalDate day = LocalDate.of(2026, 12, 19);

        var slots = StatsGrain.HOUR.slots(new StatsRange(day, day), WARSAW, LATER);

        assertThat(slots).hasSize(24);
        assertThat(slots.getFirst()).isEqualTo(day.atStartOfDay());
        assertThat(slots.getLast()).isEqualTo(LocalDateTime.of(2026, 12, 19, 23, 0));
    }

    @Test
    void onClockChangeDays_theLocalHoursAreListedOnce() {
        LocalDate spring = LocalDate.of(2026, 3, 29);
        LocalDate autumn = LocalDate.of(2026, 10, 25);

        assertThat(StatsGrain.HOUR.slots(new StatsRange(spring, spring), WARSAW, LATER))
                .hasSize(23).doesNotContain(LocalDateTime.of(2026, 3, 29, 2, 0));
        assertThat(StatsGrain.HOUR.slots(new StatsRange(autumn, autumn), WARSAW, LATER))
                .hasSize(24).doesNotHaveDuplicates();
    }

    @Test
    void today_stopsAtTheCurrentHour() {
        LocalDate day = LocalDate.of(2026, 12, 19);
        Instant now = Instant.parse("2026-12-19T15:15:00Z");

        var slots = StatsGrain.HOUR.slots(new StatsRange(day, day), WARSAW, now);

        assertThat(slots.getLast()).isEqualTo(LocalDateTime.of(2026, 12, 19, 16, 0));
    }

    @Test
    void hoursFallBackToDays_pastAWeek() {
        LocalDate from = LocalDate.of(2026, 12, 1);

        assertThat(StatsGrain.HOUR.within(new StatsRange(from, from.plusDays(6)))).isEqualTo(StatsGrain.HOUR);
        assertThat(StatsGrain.HOUR.within(new StatsRange(from, from.plusDays(7)))).isEqualTo(StatsGrain.DAY);
        assertThat(StatsGrain.DAY.slots(new StatsRange(from, from.plusDays(2)), WARSAW, LATER)).hasSize(3);
    }
}
