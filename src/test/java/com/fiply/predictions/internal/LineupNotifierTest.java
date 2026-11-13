package com.fiply.predictions.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.shared.events.FixtureLineupsAnnouncedEvent;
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
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LineupNotifierTest {

    private static final long FIXTURE = 777L;
    private static final UUID BETTOR = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-11-13T18:45:00Z");

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    NotificationsApi notifications;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private LineupNotifier notifier() {
        return new LineupNotifier(repository, fixturePort, new PredictionLock(Clock.fixed(NOW, ZoneOffset.UTC)),
                notifications, eventPublisher);
    }

    private void fixtureKicksOffAt(OffsetDateTime kickoff) {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.FixtureView(FIXTURE, 10L, 2026, kickoff, true, false)));
    }

    private static FixturePort.FixtureListItem germanyAgainstSlovakia() {
        return new FixturePort.FixtureListItem(FIXTURE, 10L, OffsetDateTime.parse("2026-11-13T19:45:00Z"), null,
                FixturePort.FixtureState.UPCOMING, null,
                new FixturePort.TeamRef(25L, "Germany", "GER", null),
                new FixturePort.TeamRef(773L, "Slovakia", "SVK", null),
                null, null, null, null, null, null, null);
    }

    @Test
    void theBettorsOfAMatchStillOpenAreToldTheLineUpsAreOut() {
        fixtureKicksOffAt(OffsetDateTime.parse("2026-11-13T19:45:00Z"));
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR));
        when(fixturePort.listFixtures(List.of(FIXTURE))).thenReturn(List.of(germanyAgainstSlovakia()));
        LineupNotifier notifier = notifier();

        notifier.onLineupsAnnounced(new FixtureLineupsAnnouncedEvent(FIXTURE, NOW));
        ArgumentCaptor<FixtureLineupsDetected> detected = ArgumentCaptor.forClass(FixtureLineupsDetected.class);
        verify(eventPublisher).publishEvent(detected.capture());
        notifier.onLineupsDetected(detected.getValue());

        PushMessage message = sent().getFirst();
        assertThat(message.userId()).isEqualTo(BETTOR);
        assertThat(message.category()).isEqualTo(PushCategory.MATCH_LINEUPS);
        assertThat(message.titleKey()).isEqualTo("push_lineups_title");
        assertThat(message.bodyKey()).isEqualTo("push_lineups_body");
        assertThat(message.bodyArgs()).containsExactly("Germany", "Slovakia");
        assertThat(message.data()).containsEntry("type", "LINEUPS_ANNOUNCED").containsEntry("fixtureId", "777");
        assertThat(message.richText()).isEqualTo(PushText.of("push_v2_lineups_title", List.of("Germany", "Slovakia"),
                "push_v2_lineups_body", List.of("Germany", "Slovakia")));
    }

    @Test
    void nobodyIsToldOnceTheBetsAreLocked() {
        fixtureKicksOffAt(OffsetDateTime.ofInstant(NOW.minusSeconds(60), ZoneOffset.UTC));

        notifier().onLineupsAnnounced(new FixtureLineupsAnnouncedEvent(FIXTURE, NOW));

        verify(repository, never()).findBettorsOfFixture(anyLong());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void aMatchNobodyBetOnSendsNothing() {
        fixtureKicksOffAt(OffsetDateTime.parse("2026-11-13T19:45:00Z"));
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of());

        notifier().onLineupsAnnounced(new FixtureLineupsAnnouncedEvent(FIXTURE, NOW));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @SuppressWarnings("unchecked")
    private List<PushMessage> sent() {
        ArgumentCaptor<Collection<PushMessage>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(notifications).send(captor.capture());
        return List.copyOf(captor.getValue());
    }
}
