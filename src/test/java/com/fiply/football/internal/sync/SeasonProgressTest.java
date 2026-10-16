package com.fiply.football.internal.sync;

import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.internal.domain.League;
import com.fiply.football.internal.domain.Season;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SeasonProgressTest {

    private static final Clock TODAY = Clock.fixed(Instant.parse("2026-10-15T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    FixtureRepository fixtureRepository;

    private SeasonProgress progress() {
        return new SeasonProgress(fixtureRepository, TODAY);
    }

    private static Season endingOn(String endDate) {
        League league = League.fromApi(1L, "World Cup", "Cup", null, "World", null, null);
        return Season.fromApi(league, 2026, LocalDate.parse("2026-06-11"),
                endDate == null ? null : LocalDate.parse(endDate), true);
    }

    @Test
    void aSeasonThatEndedOverAWeekAgoWithNothingLeftToPlayIsOver() {
        Season season = endingOn("2026-07-19");
        when(fixtureRepository.existsBySeasonAndStatusIn(season, SeasonProgress.STILL_TO_PLAY)).thenReturn(false);

        assertThat(progress().concluded(season)).isTrue();
    }

    @Test
    void aSeasonPastItsEndDateWithAMatchStillToPlayIsNotOver() {
        Season season = endingOn("2026-07-19");
        when(fixtureRepository.existsBySeasonAndStatusIn(season, SeasonProgress.STILL_TO_PLAY)).thenReturn(true);

        assertThat(progress().concluded(season)).isFalse();
    }

    @Test
    void aSeasonWithinAWeekOfItsEndDateIsNotOverYet() {
        assertThat(progress().concluded(endingOn("2026-10-08"))).isFalse();
        verify(fixtureRepository, never()).existsBySeasonAndStatusIn(any(), any());
    }

    @Test
    void aSeasonWithoutAnEndDateIsNeverTakenForOver() {
        assertThat(progress().concluded(endingOn(null))).isFalse();
    }
}
