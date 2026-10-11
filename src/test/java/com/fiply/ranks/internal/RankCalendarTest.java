package com.fiply.ranks.internal;

import com.fiply.shared.CompetitionCalendar;
import com.fiply.shared.CompetitionCalendar.SeasonSpan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class RankCalendarTest {

    @Mock
    CompetitionCalendar competitionCalendar;

    private RankCalendar calendar() {
        return new RankCalendar(competitionCalendar, RankEngineTest.defaults(),
                Clock.fixed(Instant.parse("2026-09-29T10:00:00Z"), ZoneOffset.UTC));
    }

    private void noTournament() {
        lenient().when(competitionCalendar.spansOverlapping(anyCollection(), any(), any())).thenReturn(List.of());
    }

    private void worldCupUntil(LocalDate lastDay) {
        lenient().when(competitionCalendar.spansOverlapping(anyCollection(), any(), any())).thenReturn(List.of(
                new SeasonSpan(1L, 2026, LocalDate.of(2026, 6, 11), lastDay)));
    }

    @Test
    void autumnRunsFromAugustToTheEndOfDecember() {
        noTournament();

        RankSeason season = calendar().seasonOn(LocalDate.of(2026, 9, 29)).orElseThrow();

        assertThat(season.key()).isEqualTo("2026-AUTUMN");
        assertThat(season.startsOn()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(season.lastDay()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void springEndsWithJuneAndJulyIsTheBreak() {
        noTournament();
        RankCalendar calendar = calendar();

        assertThat(calendar.seasonOn(LocalDate.of(2027, 3, 1))).map(RankSeason::key).contains("2027-SPRING");
        assertThat(calendar.seasonOn(LocalDate.of(2027, 6, 30))).isPresent();
        assertThat(calendar.seasonOn(LocalDate.of(2027, 7, 1))).as("July is the break").isEmpty();
        assertThat(calendar.latestStarted(LocalDate.of(2027, 7, 10)).key())
                .as("during the break the card shows the spring that just ended")
                .isEqualTo("2027-SPRING");
        assertThat(calendar.nextStart(LocalDate.of(2027, 7, 10))).isEqualTo(LocalDate.of(2027, 8, 1));
    }

    @Test
    void aWorldCupStretchesSpringToItsFinal() {
        worldCupUntil(LocalDate.of(2026, 7, 19));
        RankCalendar calendar = calendar();

        RankSeason spring = calendar.spring(2026);

        assertThat(spring.lastDay()).isEqualTo(LocalDate.of(2026, 7, 19));
        assertThat(calendar.seasonOn(LocalDate.of(2026, 7, 19))).isPresent();
        assertThat(calendar.seasonOn(LocalDate.of(2026, 7, 20))).isEmpty();
    }

    @Test
    void theStretchNeverReachesAugust() {
        worldCupUntil(LocalDate.of(2026, 8, 9));

        assertThat(calendar().spring(2026).lastDay()).isEqualTo(LocalDate.of(2026, 7, 31));
    }

    @Test
    void theSeasonJustEndedStaysOpenForFourDaysUnlessItIsFrozen() {
        noTournament();
        RankCalendar calendar = calendar();

        assertThat(calendar.openSeasons(LocalDate.of(2027, 1, 3), Set.of())).extracting(RankSeason::key)
                .containsExactly("2027-SPRING", "2026-AUTUMN");
        assertThat(calendar.openSeasons(LocalDate.of(2027, 1, 5), Set.of())).extracting(RankSeason::key)
                .containsExactly("2027-SPRING");
        assertThat(calendar.openSeasons(LocalDate.of(2027, 1, 3), Set.of("2026-AUTUMN"))).extracting(RankSeason::key)
                .containsExactly("2027-SPRING");
    }

    @Test
    void autumnIsFollowedBySpringOnTheFirstOfJanuary() {
        noTournament();

        assertThat(calendar().nextStart(LocalDate.of(2026, 9, 29))).isEqualTo(LocalDate.of(2027, 1, 1));
    }
}
