package com.fiply.shared;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class StatsRangeTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    @Test
    void withoutDates_theRangeIsTheLastThirtyDays() {
        StatsRange range = StatsRange.of(null, null, TODAY);

        assertThat(range.from()).isEqualTo(LocalDate.of(2026, 11, 18));
        assertThat(range.to()).isEqualTo(TODAY);
        assertThat(range.days()).hasSize(30);
    }

    @Test
    void theEndNeverLiesPastToday_andSwappedDatesAreTurnedAround() {
        assertThat(StatsRange.of(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 5), TODAY).to()).isEqualTo(TODAY);
        assertThat(StatsRange.of(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), TODAY))
                .isEqualTo(new StatsRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)));
    }

    @Test
    void aRangeLongerThanTwoYears_keepsItsLastDays() {
        StatsRange range = StatsRange.of(LocalDate.of(2015, 1, 1), TODAY, TODAY);

        assertThat(range.days()).hasSize(StatsRange.MAX_DAYS);
        assertThat(range.to()).isEqualTo(TODAY);
        assertThat(range.endExclusive()).isEqualTo(TODAY.plusDays(1));
    }
}
