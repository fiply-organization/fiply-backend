package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.shared.game.CardsBucket;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.CompetitionPort;
import com.typer.predictions.internal.port.CurrentUserPort;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.predictions.internal.port.FixturePort.FixtureListItem;
import com.typer.predictions.internal.port.FixturePort.FixtureState;
import com.typer.predictions.internal.port.FixturePort.TeamRef;
import com.typer.predictions.internal.port.GroupContextPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureDaysQueryTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private static final long LA_LIGA = 1001L;
    private static final long PREMIER_LEAGUE = 1002L;
    private static final UUID USER = UUID.randomUUID();
    private static final YearMonth MONTH = YearMonth.of(2026, 8);
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-08-01T06:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(), ZoneOffset.UTC);

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    CompetitionPort competitionPort;

    @Mock
    GroupContextPort groupContextPort;

    @Mock
    CurrentUserPort currentUserPort;

    private PredictionQueryService service() {
        return new PredictionQueryService(repository, fixturePort, competitionPort, groupContextPort, currentUserPort,
                new PredictionLock(CLOCK), CLOCK);
    }

    private static FixtureListItem item(long id, long leagueApiId, String kickoff, String matchDay, FixtureState state) {
        return new FixtureListItem(id, leagueApiId, OffsetDateTime.parse(kickoff), LocalDate.parse(matchDay),
                state, null,
                new TeamRef(id * 10, "Home" + id, "H" + id, "h" + id),
                new TeamRef(id * 10 + 1, "Away" + id, "A" + id, "a" + id),
                null, null, null, null, null, null, null);
    }

    @Test
    void reportsEachDayOnceEvenWhenItHasSeveralMatches() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(MONTH, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, "2026-08-02T18:00:00Z", "2026-08-02", FixtureState.UPCOMING),
                item(200, PREMIER_LEAGUE, "2026-08-02T20:00:00Z", "2026-08-02", FixtureState.UPCOMING),
                item(300, LA_LIGA, "2026-08-05T18:00:00Z", "2026-08-05", FixtureState.UPCOMING)));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of());

        assertThat(service().fixtureDays(MONTH, null, null, ZONE).days())
                .containsExactly(LocalDate.parse("2026-08-02"), LocalDate.parse("2026-08-05"));
    }

    @Test
    void aLateKickoffCountsAsTheDayTheDisplayZoneSaysNotUtc() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(MONTH, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, "2026-08-02T23:30:00Z", "2026-08-03", FixtureState.UPCOMING)));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of());

        assertThat(service().fixtureDays(MONTH, null, null, ZONE).days())
                .as("23:30 UTC is already the next day in Europe/Warsaw, and the list agrees")
                .containsExactly(LocalDate.parse("2026-08-03"));
    }

    @Test
    void aDayWhoseOnlyMatchesTheFilterHidesCountsAsEmpty() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(MONTH, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, "2026-08-02T18:00:00Z", "2026-08-02", FixtureState.UPCOMING),
                item(300, LA_LIGA, "2026-08-05T18:00:00Z", "2026-08-05", FixtureState.UPCOMING)));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection()))
                .thenReturn(List.of(UserPrediction.exactScore(USER, 100, 2, 1),
                        UserPrediction.scorer(USER, 100, 4003),
                        UserPrediction.assist(USER, 100, 4004),
                        UserPrediction.cards(USER, 100, CardsBucket.NONE)));

        assertThat(service().fixtureDays(MONTH, FixtureFilter.TO_PREDICT, null, ZONE).days())
                .as("the day I already bet on in full drops out under TO_PREDICT")
                .containsExactly(LocalDate.parse("2026-08-05"));
    }

    @Test
    void groupScopeNarrowsTheCalendarToItsCompetitions() {
        UUID groupId = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(groupContextPort.leaguesTrackedByGroup(USER, groupId)).thenReturn(Optional.of(Set.of(PREMIER_LEAGUE)));
        when(fixturePort.listFixtures(MONTH, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, "2026-08-02T18:00:00Z", "2026-08-02", FixtureState.UPCOMING),
                item(200, PREMIER_LEAGUE, "2026-08-09T18:00:00Z", "2026-08-09", FixtureState.UPCOMING)));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of());

        assertThat(service().fixtureDays(MONTH, null, groupId, ZONE).days())
                .containsExactly(LocalDate.parse("2026-08-09"));
    }

    @Test
    void aMonthWithNothingInItComesBackEmpty() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(MONTH, ZONE)).thenReturn(List.of());

        assertThat(service().fixtureDays(MONTH, null, null, ZONE).days()).isEmpty();
    }

    @Test
    void eachDaySaysWhetherItsMatchesAreInMyGroupsCompetitionsOrElsewhere() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(MONTH, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, "2026-08-02T18:00:00Z", "2026-08-02", FixtureState.UPCOMING),
                item(200, PREMIER_LEAGUE, "2026-08-02T20:00:00Z", "2026-08-02", FixtureState.UPCOMING),
                item(300, PREMIER_LEAGUE, "2026-08-05T18:00:00Z", "2026-08-05", FixtureState.UPCOMING)));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of());
        when(groupContextPort.leaguesTrackedByAnyGroup(USER)).thenReturn(Set.of(LA_LIGA));

        assertThat(service().fixtureDays(MONTH, null, null, ZONE).markers()).containsExactly(
                new FixtureDays.DayMarker(LocalDate.parse("2026-08-02"), true, true),
                new FixtureDays.DayMarker(LocalDate.parse("2026-08-05"), false, true));
    }
}
