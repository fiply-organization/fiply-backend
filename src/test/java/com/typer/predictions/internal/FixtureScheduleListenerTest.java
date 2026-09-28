package com.typer.predictions.internal;

import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.events.FixtureReopenedEvent;
import com.typer.shared.events.FixtureRescheduledEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FixtureScheduleListenerTest {

    private static final long FIXTURE = 9001L;
    private static final long LEAGUE = 1001L;
    private static final OffsetDateTime MOVED = OffsetDateTime.parse("2026-07-12T14:00:00Z");

    @Mock
    FixturePort fixturePort;

    @Mock
    UserPredictionRepository repository;

    @InjectMocks
    FixtureScheduleListener listener;

    @Test
    void onFixtureRescheduled_takesTheNewKickoffFromFootballRatherThanFromTheEvent() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, true, false)));
        when(repository.moveKickoff(FIXTURE, MOVED)).thenReturn(4);

        listener.onFixtureRescheduled(new FixtureRescheduledEvent(FIXTURE, Instant.now()));

        verify(repository).moveKickoff(FIXTURE, MOVED);
    }

    @Test
    void aPostponedMatchBackOnTheCalendarClearsItsVoidBets() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, true, false)));

        listener.onFixtureReopened(new FixtureReopenedEvent(FIXTURE, Instant.now()));

        verify(repository).deleteVoidedOfFixture(FIXTURE);
    }

    @Test
    void aReopeningHeardAfterTheMatchWasPostponedAgainClearsNothing() {
        when(fixturePort.find(FIXTURE))
                .thenReturn(Optional.of(new FixturePort.FixtureView(FIXTURE, LEAGUE, 2026, MOVED, false, true)));

        listener.onFixtureReopened(new FixtureReopenedEvent(FIXTURE, Instant.now()));

        verifyNoInteractions(repository);
    }

    @Test
    void onFixtureRescheduled_matchWeDoNotKnow_leavesEveryBetAlone() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.empty());

        listener.onFixtureRescheduled(new FixtureRescheduledEvent(FIXTURE, Instant.now()));

        verifyNoInteractions(repository);
    }
}
