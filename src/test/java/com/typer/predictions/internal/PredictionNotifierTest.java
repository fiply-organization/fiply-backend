package com.typer.predictions.internal;

import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushMessage;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.events.FixtureKickedOffEvent;
import com.typer.shared.events.FixtureScoreChangedEvent;
import com.typer.shared.game.CardsBucket;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PredictionNotifierTest {

    private static final long FIXTURE = 555L;
    private static final UUID BETTOR = UUID.randomUUID();
    private static final UUID OTHER_BETTOR = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-08-02T20:15:00Z");

    @Mock
    UserPredictionRepository repository;

    @Mock
    FixturePort fixturePort;

    @Mock
    NotificationsApi notifications;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private PredictionNotifier notifier() {
        return new PredictionNotifier(repository, fixturePort, notifications, eventPublisher,
                Clock.fixed(NOW.plusSeconds(5), ZoneOffset.UTC));
    }

    private void goalIsDetectedAndDelivered() {
        PredictionNotifier notifier = notifier();
        notifier.onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW));
        ArgumentCaptor<FixtureGoalDetected> captor = ArgumentCaptor.forClass(FixtureGoalDetected.class);
        verify(eventPublisher).publishEvent(captor.capture());
        notifier.onGoalDetected(captor.getValue());
    }

    private void scoreIs(int home, int away) {
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.of(
                new FixturePort.MatchTruth(home, away, Set.of(), Set.of(), CardsBucket.NONE)));
    }

    @SuppressWarnings("unchecked")
    private List<PushMessage> captureSent() {
        ArgumentCaptor<Collection<PushMessage>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(notifications).send(captor.capture());
        return List.copyOf(captor.getValue());
    }

    @Test
    void aGoalRetriedMinutesLaterIsNotPushed() {
        notifier().onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW.minusSeconds(600)));

        verify(eventPublisher, never()).publishEvent(any());
        verify(notifications, never()).send(any());
    }

    @Test
    void aGoalReachesEverybodyWhoBetOnThatMatch() {
        when(repository.findByFixtureApiId(FIXTURE)).thenReturn(List.of(
                UserPrediction.exactScore(BETTOR, FIXTURE, 3, 1),
                UserPrediction.scorer(BETTOR, FIXTURE, 7001L),
                UserPrediction.exactScore(OTHER_BETTOR, FIXTURE, 1, 1)));
        scoreIs(1, 0);

        goalIsDetectedAndDelivered();

        List<PushMessage> sent = captureSent();
        assertThat(sent).extracting(PushMessage::userId)
                .as("two bets by one player are still one push")
                .containsExactlyInAnyOrder(BETTOR, OTHER_BETTOR);
    }

    @Test
    void nobodyBetSoNothingIsSentAndTheMatchIsNotEvenRead() {
        when(repository.findByFixtureApiId(FIXTURE)).thenReturn(List.of());

        notifier().onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW));

        verify(eventPublisher, never()).publishEvent(any(FixtureGoalDetected.class));
        verify(fixturePort, never()).matchTruth(FIXTURE);
    }

    @Test
    void theProviderIsNotCalledWhileTheListenerStillHoldsItsTransaction() {
        when(repository.findByFixtureApiId(FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(BETTOR, FIXTURE, 3, 1)));
        scoreIs(1, 0);

        notifier().onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW));

        verify(notifications, never()).send(any());
        verify(eventPublisher).publishEvent(any(FixtureGoalDetected.class));
    }

    @Test
    void theMessageCarriesKeysAndArgumentsRatherThanReadyProse() {
        when(repository.findByFixtureApiId(FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(BETTOR, FIXTURE, 3, 1)));
        scoreIs(2, 1);

        goalIsDetectedAndDelivered();

        PushMessage message = captureSent().getFirst();
        assertThat(message.category()).isEqualTo(com.typer.notifications.PushCategory.MATCH_GOAL);
        assertThat(message.titleKey()).isEqualTo("push.goal.title");
        assertThat(message.bodyArgs())
                .as("the client renders the text from its own strings, so the backend ships no wording")
                .containsExactly("2", "1");
        assertThat(message.data()).containsEntry("type", "SCORE_CHANGED")
                .containsEntry("fixtureId", "555");
    }

    @Test
    void aMatchWithoutAKnownScoreIsSkipped() {
        when(repository.findByFixtureApiId(FIXTURE))
                .thenReturn(List.of(UserPrediction.exactScore(BETTOR, FIXTURE, 3, 1)));
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.empty());

        notifier().onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW));

        verify(eventPublisher, never()).publishEvent(any(FixtureGoalDetected.class));
    }

    @Test
    void settlingTellsWinnersAndLosersApart() {
        notifier().onFixtureSettled(new FixtureSettled(FIXTURE, Map.of(
                BETTOR, new FixtureSettled.Settlement(4, false),
                OTHER_BETTOR, new FixtureSettled.Settlement(0, false))));

        List<PushMessage> sent = captureSent();
        PushMessage won = sent.stream().filter(m -> m.userId().equals(BETTOR)).findFirst().orElseThrow();
        PushMessage lost = sent.stream().filter(m -> m.userId().equals(OTHER_BETTOR)).findFirst().orElseThrow();

        assertThat(won.category()).isEqualTo(com.typer.notifications.PushCategory.MATCH_RESULT);
        assertThat(won.titleKey()).isEqualTo("push.settled.won.title");
        assertThat(won.bodyArgs()).containsExactly("4");
        assertThat(lost.titleKey()).isEqualTo("push.settled.lost.title");
        assertThat(lost.bodyArgs()).isEmpty();
    }

    @Test
    void aCancelledMatchIsNotALostBet() {
        notifier().onFixtureSettled(new FixtureSettled(FIXTURE,
                Map.of(BETTOR, new FixtureSettled.Settlement(0, true))));

        assertThat(captureSent())
                .singleElement()
                .extracting(PushMessage::titleKey)
                .as("telling somebody they lost a bet on a game nobody played is simply untrue")
                .isEqualTo("push.settled.void.title");
    }

    @Test
    void aKickOffReachesEverybodyWhoBetWithTheTeamsNamed() {
        when(repository.findByFixtureApiId(FIXTURE)).thenReturn(List.of(
                UserPrediction.exactScore(BETTOR, FIXTURE, 3, 1),
                UserPrediction.exactScore(OTHER_BETTOR, FIXTURE, 1, 1)));
        when(fixturePort.listFixtures(List.of(FIXTURE))).thenReturn(List.of(new FixturePort.FixtureListItem(
                FIXTURE, 39L, NOW.atOffset(ZoneOffset.UTC), null, FixturePort.FixtureState.LIVE, 1,
                new FixturePort.TeamRef(1L, "Legia", "LEG", null),
                new FixturePort.TeamRef(2L, "Lech", "LPO", null),
                0, 0, null, null, null)));
        PredictionNotifier notifier = notifier();

        notifier.onKickedOff(new FixtureKickedOffEvent(FIXTURE, NOW));
        ArgumentCaptor<FixtureKickoffDetected> captor = ArgumentCaptor.forClass(FixtureKickoffDetected.class);
        verify(eventPublisher).publishEvent(captor.capture());
        notifier.onKickoffDetected(captor.getValue());

        List<PushMessage> sent = captureSent();
        assertThat(sent).extracting(PushMessage::userId).containsExactlyInAnyOrder(BETTOR, OTHER_BETTOR);
        assertThat(sent.getFirst().category()).isEqualTo(com.typer.notifications.PushCategory.MATCH_START);
        assertThat(sent.getFirst().titleKey()).isEqualTo("push.kickoff.title");
        assertThat(sent.getFirst().bodyArgs()).containsExactly("Legia", "Lech");
    }

    @Test
    void aKickOffRetriedMinutesLaterIsNotPushed() {
        notifier().onKickedOff(new FixtureKickedOffEvent(FIXTURE, NOW.minusSeconds(600)));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void aPostponedMatchSaysSoRatherThanThatItWasCalledOff() {
        when(fixturePort.find(FIXTURE)).thenReturn(Optional.of(new FixturePort.FixtureView(
                FIXTURE, 39L, 2026, NOW.atOffset(ZoneOffset.UTC).plusDays(3), false, true)));

        notifier().onFixtureSettled(new FixtureSettled(FIXTURE,
                Map.of(BETTOR, new FixtureSettled.Settlement(0, true))));

        PushMessage message = captureSent().getFirst();
        assertThat(message.titleKey())
                .as("the player has to bet again once the match gets a new date, so they need to know why")
                .isEqualTo("push.settled.postponed.title");
        assertThat(message.bodyKey()).isEqualTo("push.settled.postponed.body");
    }

    @Test
    void settlingNobodySendsNothing() {
        notifier().onFixtureSettled(new FixtureSettled(FIXTURE, Map.of()));

        verify(notifications, never()).send(any());
    }
}
