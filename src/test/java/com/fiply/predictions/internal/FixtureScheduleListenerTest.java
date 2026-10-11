package com.fiply.predictions.internal;

import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.shared.events.FixturePostponedEvent;
import com.fiply.shared.events.FixtureReopenedEvent;
import com.fiply.shared.events.FixtureRescheduledEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureScheduleListenerTest {

    private static final long FIXTURE = 9001L;
    private static final long LEAGUE = 1001L;
    private static final OffsetDateTime MOVED = OffsetDateTime.parse("2026-07-12T14:00:00Z");
    private static final Instant NOW = Instant.parse("2026-07-01T12:00:00Z");
    private static final UUID BETTOR = UUID.randomUUID();

    @Mock
    FixturePort fixturePort;

    @Mock
    UserPredictionRepository repository;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private FixtureScheduleListener listener() {
        return new FixtureScheduleListener(fixturePort, repository, eventPublisher, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void onFixtureRescheduled_takesTheNewKickoffFromFootballRatherThanFromTheEvent() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, true, false)));
        when(repository.moveKickoff(FIXTURE, MOVED)).thenReturn(4);

        listener().onFixtureRescheduled(new FixtureRescheduledEvent(FIXTURE, Instant.now()));

        verify(repository).moveKickoff(FIXTURE, MOVED);
    }

    @Test
    void aPostponedMatchHoldsItsBetsInsteadOfVoidingThemAndTellsTheBettors() {
        OffsetDateTime heldAt = NOW.atOffset(ZoneOffset.UTC);
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, false, true)));
        when(repository.holdPendingOfFixture(FIXTURE, heldAt)).thenReturn(2);
        when(repository.findUsersHeldAt(FIXTURE, heldAt)).thenReturn(Set.of(BETTOR));
        when(fixturePort.listFixtures(List.of(FIXTURE))).thenReturn(List.of(new FixturePort.FixtureListItem(
                FIXTURE, LEAGUE, MOVED, MOVED.toLocalDate(), FixturePort.FixtureState.POSTPONED, null,
                new FixturePort.TeamRef(1, "Home", "HOM", null), new FixturePort.TeamRef(2, "Away", "AWY", null),
                null, null, null, null, null, null, null)));

        listener().onFixturePostponed(new FixturePostponedEvent(FIXTURE, NOW));

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(published.capture());
        assertThat(published.getValue())
                .isEqualTo(new FixturePostponementDetected(FIXTURE, "Home", "Away", Set.of(BETTOR)));
    }

    @Test
    void aPostponementDeliveredAgainHoldsNothingNewAndTellsNobody() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, false, true)));
        when(repository.holdPendingOfFixture(anyLong(), any())).thenReturn(0);

        listener().onFixturePostponed(new FixturePostponedEvent(FIXTURE, NOW));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void aPostponementHeardAfterTheMatchGotItsNewDateHoldsNothing() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, true, false)));

        listener().onFixturePostponed(new FixturePostponedEvent(FIXTURE, NOW));

        verifyNoInteractions(repository);
    }

    @Test
    void aPostponedMatchBackOnTheCalendarClearsItsHeldBets() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, true, false)));

        listener().onFixtureReopened(new FixtureReopenedEvent(FIXTURE, Instant.now()));

        verify(repository).deleteHeldOfFixture(FIXTURE);
    }

    @Test
    void aReopeningHeardAfterTheMatchWasPostponedAgainClearsNothing() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, false, true)));

        listener().onFixtureReopened(new FixtureReopenedEvent(FIXTURE, Instant.now()));

        verifyNoInteractions(repository);
    }

    @Test
    void onFixtureRescheduled_matchWeDoNotKnow_leavesEveryBetAlone() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        listener().onFixtureRescheduled(new FixtureRescheduledEvent(FIXTURE, Instant.now()));

        verifyNoInteractions(repository);
    }
}
