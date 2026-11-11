package com.fiply.football.internal;

import com.fiply.IntegrationTest;
import com.fiply.football.FixtureInfo;
import com.fiply.football.FootballApi;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/fixture-day-zone-seed.sql")
class FixtureDayZoneIntegrationTest {

    private static final long LEAGUE = 910031L;
    private static final long LATE_KICKOFF = 910031L;
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");

    @Autowired
    FootballApi footballApi;

    @Test
    void aLateKickoffBelongsToTheDayOnThePlayersOwnClock() {
        assertThat(footballApi.fixtures(LocalDate.parse("2026-07-06"), NEW_YORK))
                .filteredOn(fixture -> fixture.leagueApiId() == LEAGUE)
                .as("23:30 UTC is 19:30 in New York, still the sixth there")
                .extracting(FixtureInfo::apiId)
                .containsExactly(LATE_KICKOFF);
        assertThat(footballApi.fixtures(LocalDate.parse("2026-07-07"), null))
                .filteredOn(fixture -> fixture.leagueApiId() == LEAGUE)
                .as("without a zone the day is Warsaw's, where the same kickoff is 01:30 on the seventh")
                .extracting(FixtureInfo::apiId)
                .containsExactly(LATE_KICKOFF);
    }

    @Test
    void theCalendarNamesTheDayInTheSameZoneItWasAskedIn() {
        assertThat(footballApi.fixtures(YearMonth.of(2026, 7), NEW_YORK))
                .filteredOn(fixture -> fixture.apiId() == LATE_KICKOFF)
                .extracting(FixtureInfo::matchDay)
                .containsExactly(LocalDate.parse("2026-07-06"));
    }
}
