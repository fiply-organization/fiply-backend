package com.fiply.football.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.CompetitionCalendar;
import com.fiply.shared.CompetitionCalendar.Phase;
import com.fiply.shared.CompetitionCalendar.SeasonFacts;
import com.fiply.shared.CompetitionCalendar.SeasonSpan;
import com.fiply.shared.game.CompetitionSeason;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/competition-calendar-seed.sql")
class CompetitionCalendarIntegrationTest {

    private static final CompetitionSeason NOT_STARTED = new CompetitionSeason(947001L, 2026);
    private static final CompetitionSeason RUNNING = new CompetitionSeason(947002L, 2026);
    private static final CompetitionSeason DONE = new CompetitionSeason(947003L, 2025);
    private static final CompetitionSeason WITHOUT_FIXTURES = new CompetitionSeason(947003L, 2026);
    private static final CompetitionSeason UNKNOWN = new CompetitionSeason(947099L, 2026);

    @Autowired
    CompetitionCalendar calendar;

    @Test
    void everySeasonGetsItsPhaseFromItsOwnFixtures() {
        Map<CompetitionSeason, SeasonFacts> facts =
                calendar.facts(List.of(NOT_STARTED, RUNNING, DONE, WITHOUT_FIXTURES, UNKNOWN, RUNNING));

        assertThat(facts).containsOnlyKeys(NOT_STARTED, RUNNING, DONE, WITHOUT_FIXTURES);
        assertThat(facts.get(NOT_STARTED).phase()).isEqualTo(Phase.UPCOMING);
        assertThat(facts.get(RUNNING).phase())
                .as("one match is played and another is still ahead")
                .isEqualTo(Phase.IN_PLAY);
        assertThat(facts.get(DONE).phase())
                .as("a called-off match closes a season as much as a played one")
                .isEqualTo(Phase.FINISHED);
        assertThat(facts.get(WITHOUT_FIXTURES).phase())
                .as("a sibling season of the same league must not borrow the other season's fixtures")
                .isEqualTo(Phase.UPCOMING);
    }

    @Test
    void anEmptyRequestAsksNothing() {
        assertThat(calendar.facts(List.of())).isEmpty();
    }

    @Test
    void spansComeFromTheFirstAndLastKickoffWhenTheSeasonHasNoDates() {
        LocalDate today = LocalDate.now();

        List<SeasonSpan> spans = calendar.spansOverlapping(List.of(947003L), today.minusDays(450), today.minusDays(350));

        assertThat(spans).singleElement().satisfies(span -> {
            assertThat(span.seasonYear()).isEqualTo(2025);
            assertThat(span.startsOn()).isBetween(today.minusDays(401), today.minusDays(399));
            assertThat(span.lastDay()).isBetween(today.minusDays(301), today.minusDays(299));
        });
    }
}
