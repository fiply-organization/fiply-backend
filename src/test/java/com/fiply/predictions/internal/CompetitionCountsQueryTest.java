package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPrediction;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.CompetitionPort;
import com.fiply.predictions.internal.port.CurrentUserPort;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.FixturePort.FixtureListItem;
import com.fiply.predictions.internal.port.FixturePort.FixtureState;
import com.fiply.predictions.internal.port.FixturePort.TeamRef;
import com.fiply.predictions.internal.port.GroupContextPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class CompetitionCountsQueryTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private static final long LA_LIGA = 1001L;
    private static final long PREMIER_LEAGUE = 1002L;
    private static final UUID USER = UUID.randomUUID();
    private static final LocalDate DATE = LocalDate.parse("2026-07-06");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-07-06T12:00:00Z");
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
        return new PredictionQueryService(repository, fixturePort, competitionPort, groupContextPort, currentUserPort, new PredictionLock(CLOCK), CLOCK);
    }

    private void stubWorld() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(DATE, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, FixtureState.UPCOMING, NOW.plusHours(2)),
                item(200, LA_LIGA, FixtureState.UPCOMING, NOW.plusHours(2)),
                item(300, LA_LIGA, FixtureState.LIVE, NOW.minusMinutes(30)),
                item(400, PREMIER_LEAGUE, FixtureState.FINISHED, NOW.minusHours(3))
        ));
        lenient().when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of(
                UserPrediction.exactScore(USER, 200, 2, 1)
        ));
    }

    @Test
    void withoutFilter_countsEveryFixturePerCompetition() {
        stubWorld();

        assertThat(counts(service().competitionCounts(DATE, null, null, ZONE)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(LA_LIGA, 3, PREMIER_LEAGUE, 1));
        verify(repository, never()).findByUserIdAndFixtureApiIdIn(any(), anyCollection());
    }

    @Test
    void toPredictFilter_keepsUpcomingFixturesWithAMarketLeftToPick() {
        stubWorld();

        assertThat(counts(service().competitionCounts(DATE, FixtureFilter.TO_PREDICT, null, ZONE)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(LA_LIGA, 2));
    }

    @Test
    void resolvedFilter_ignoresAFinishedFixtureTheUserNeverBetOn() {
        stubWorld();

        assertThat(service().competitionCounts(DATE, FixtureFilter.RESOLVED, null, ZONE))
                .as("the only finished fixture here carries no bet of mine, and this is the Typy tab")
                .isEmpty();
    }

    @Test
    void resolvedFilter_countsAFinishedFixtureTheUserBetOn() {
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(fixturePort.listFixtures(DATE, ZONE)).thenReturn(List.of(
                item(400, PREMIER_LEAGUE, FixtureState.FINISHED, NOW.minusHours(3))
        ));
        when(repository.findByUserIdAndFixtureApiIdIn(eq(USER), anyCollection())).thenReturn(List.of(
                UserPrediction.exactScore(USER, 400, 2, 1)
        ));

        assertThat(counts(service().competitionCounts(DATE, FixtureFilter.RESOLVED, null, ZONE)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(PREMIER_LEAGUE, 1));
    }

    @Test
    void groupId_restrictsCountsToLeaguesTrackedByThatGroup() {
        UUID groupId = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(groupContextPort.leaguesTrackedByGroup(USER, groupId)).thenReturn(Optional.of(Set.of(PREMIER_LEAGUE)));
        when(fixturePort.listFixtures(DATE, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, FixtureState.UPCOMING, NOW.plusHours(2)),
                item(400, PREMIER_LEAGUE, FixtureState.FINISHED, NOW.minusHours(3))
        ));

        assertThat(counts(service().competitionCounts(DATE, FixtureFilter.ALL, groupId, ZONE)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(PREMIER_LEAGUE, 1));
    }

    @Test
    void groupId_ofAGroupIAmNotIn_isRefusedInsteadOfLookingEmpty() {
        UUID stranger = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(groupContextPort.leaguesTrackedByGroup(USER, stranger)).thenReturn(Optional.empty());
        when(fixturePort.listFixtures(DATE, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, FixtureState.UPCOMING, NOW.plusHours(2))
        ));

        assertThatThrownBy(() -> service().competitionCounts(DATE, FixtureFilter.ALL, stranger, ZONE))
                .as("an empty answer would be indistinguishable from a group tracking nothing")
                .isInstanceOf(UnknownGroupException.class);
    }

    @Test
    void groupId_trackingNothing_returnsEmptyList() {
        UUID groupId = UUID.randomUUID();
        when(currentUserPort.currentUserId()).thenReturn(USER);
        when(groupContextPort.leaguesTrackedByGroup(USER, groupId)).thenReturn(Optional.of(Set.of()));
        when(fixturePort.listFixtures(DATE, ZONE)).thenReturn(List.of(
                item(100, LA_LIGA, FixtureState.UPCOMING, NOW.plusHours(2))
        ));

        assertThat(service().competitionCounts(DATE, FixtureFilter.ALL, groupId, ZONE)).isEmpty();
    }

    @Test
    void competitionWithNoMatchingFixture_isOmittedEntirely() {
        stubWorld();

        assertThat(service().competitionCounts(DATE, FixtureFilter.LIVE, null, ZONE))
                .extracting(CompetitionDayCount::leagueApiId)
                .containsExactly(LA_LIGA);
    }

    private static Map<Long, Integer> counts(List<CompetitionDayCount> rows) {
        return rows.stream().collect(Collectors.toMap(CompetitionDayCount::leagueApiId,
                CompetitionDayCount::matchCount, Integer::sum));
    }

    private static FixtureListItem item(long id, long leagueApiId, FixtureState state, OffsetDateTime kickoff) {
        Integer liveMinute = state == FixtureState.LIVE ? 30 : null;
        return new FixtureListItem(id, leagueApiId, kickoff, kickoff.toLocalDate(), state, liveMinute,
                new TeamRef(id * 10, "Home" + id, "H" + id, "h" + id),
                new TeamRef(id * 10 + 1, "Away" + id, "A" + id, "a" + id),
                null, null, null, null, null, null, null);
    }
}
