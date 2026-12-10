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
                Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC));
    }

    private void ekstraklasaSeasons(SeasonSpan... spans) {
        lenient().when(competitionCalendar.spansOverlapping(anyCollection(), any(), any())).thenReturn(List.of(spans));
    }

    private static SeasonSpan ekstraklasa(int year, LocalDate startsOn) {
        return new SeasonSpan(106L, year, startsOn, LocalDate.of(year + 1, 5, 22));
    }

    @Test
    void autumn2026KeepsItsOldDatesAndCountsAsActTwo() {
        ekstraklasaSeasons();

        RankSeason season = calendar().seasonOn(LocalDate.of(2026, 12, 10)).orElseThrow();

        assertThat(season.key()).isEqualTo("2026-AUTUMN");
        assertThat(season.act()).isEqualTo(2);
        assertThat(season.startsOn()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(season.lastDay()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(calendar().nextStart(LocalDate.of(2026, 12, 10))).isEqualTo(LocalDate.of(2027, 1, 1));
    }

    @Test
    void actOneRunsFromNewYearToTheThirteenthOfJune() {
        ekstraklasaSeasons(ekstraklasa(2027, LocalDate.of(2027, 7, 23)));
        RankCalendar calendar = calendar();

        RankSeason actOne = calendar.seasonOn(LocalDate.of(2027, 1, 1)).orElseThrow();

        assertThat(actOne.key()).isEqualTo("2027-SPRING");
        assertThat(actOne.act()).isEqualTo(1);
        assertThat(actOne.lastDay()).isEqualTo(LocalDate.of(2027, 6, 13));
        assertThat(calendar.seasonOn(LocalDate.of(2027, 6, 14))).as("the break between the acts").isEmpty();
        assertThat(calendar.latestStarted(LocalDate.of(2027, 7, 1)).key())
                .as("during the break the card shows the act that just ended")
                .isEqualTo("2027-SPRING");
        assertThat(calendar.nextStart(LocalDate.of(2027, 7, 1))).isEqualTo(LocalDate.of(2027, 7, 23));
    }

    @Test
    void actTwoStartsOnTheFirstMatchOfTheNewEkstraklasaSeasonAndEndsOnTheTwentiethOfDecember() {
        ekstraklasaSeasons(ekstraklasa(2026, LocalDate.of(2026, 7, 24)), ekstraklasa(2027, LocalDate.of(2027, 7, 23)));
        RankCalendar calendar = calendar();

        RankSeason actTwo = calendar.autumn(2027);

        assertThat(actTwo.startsOn()).isEqualTo(LocalDate.of(2027, 7, 23));
        assertThat(actTwo.lastDay()).isEqualTo(LocalDate.of(2027, 12, 20));
        assertThat(calendar.seasonOn(LocalDate.of(2027, 7, 22))).isEmpty();
        assertThat(calendar.seasonOn(LocalDate.of(2027, 7, 23))).map(RankSeason::key).contains("2027-AUTUMN");
        assertThat(calendar.seasonOn(LocalDate.of(2027, 12, 21))).as("the break before the next season").isEmpty();
        assertThat(calendar.latestStarted(LocalDate.of(2027, 12, 28)).key()).isEqualTo("2027-AUTUMN");
        assertThat(calendar.nextStart(LocalDate.of(2027, 12, 28))).isEqualTo(LocalDate.of(2028, 1, 1));
    }

    @Test
    void withoutTheEkstraklasaFixturesActTwoStartsOnTheSeventeenthOfJuly() {
        ekstraklasaSeasons();

        assertThat(calendar().autumn(2027).startsOn()).isEqualTo(LocalDate.of(2027, 7, 17));
    }

    @Test
    void anEkstraklasaStartInsideActOneIsIgnored() {
        ekstraklasaSeasons(ekstraklasa(2027, LocalDate.of(2027, 6, 1)));

        assertThat(calendar().autumn(2027).startsOn()).isEqualTo(LocalDate.of(2027, 7, 17));
    }

    @Test
    void actOneFollowsActTwoOfThePreviousYearAndActTwoFollowsActOne() {
        ekstraklasaSeasons();
        RankCalendar calendar = calendar();

        assertThat(calendar.previous(calendar.spring(2027)).key()).isEqualTo("2026-AUTUMN");
        assertThat(calendar.previous(calendar.autumn(2027)).key()).isEqualTo("2027-SPRING");
        assertThat(calendar.spring(2027).opensTheYear()).isTrue();
        assertThat(calendar.autumn(2027).opensTheYear()).isFalse();
    }

    @Test
    void theActJustEndedStaysOpenForFourDaysUnlessItIsFrozen() {
        ekstraklasaSeasons(ekstraklasa(2027, LocalDate.of(2027, 7, 23)));
        RankCalendar calendar = calendar();

        assertThat(calendar.openSeasons(LocalDate.of(2027, 1, 3), Set.of())).extracting(RankSeason::key)
                .containsExactly("2027-SPRING", "2026-AUTUMN");
        assertThat(calendar.openSeasons(LocalDate.of(2027, 1, 5), Set.of())).extracting(RankSeason::key)
                .containsExactly("2027-SPRING");
        assertThat(calendar.openSeasons(LocalDate.of(2027, 1, 3), Set.of("2026-AUTUMN"))).extracting(RankSeason::key)
                .containsExactly("2027-SPRING");
        assertThat(calendar.openSeasons(LocalDate.of(2027, 6, 16), Set.of())).extracting(RankSeason::key)
                .as("in the break only the act that just ended, while its grace lasts")
                .containsExactly("2027-SPRING");
        assertThat(calendar.openSeasons(LocalDate.of(2027, 6, 18), Set.of())).isEmpty();
        assertThat(calendar.openSeasons(LocalDate.of(2027, 12, 23), Set.of())).extracting(RankSeason::key)
                .containsExactly("2027-AUTUMN");
    }
}
