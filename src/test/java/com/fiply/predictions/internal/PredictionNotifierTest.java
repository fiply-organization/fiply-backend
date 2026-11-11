package com.fiply.predictions.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushMessage;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.football.FixtureEventInfo;
import com.fiply.football.MatchPeriod;
import com.fiply.notifications.PushText;
import com.fiply.predictions.internal.domain.ScorePickRow;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.LiveMatchPort;
import com.fiply.shared.events.FixtureKickedOffEvent;
import com.fiply.shared.events.FixtureScoreChangedEvent;
import com.fiply.shared.game.CardsBucket;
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
    LiveMatchPort liveMatchPort;

    @Mock
    NotificationsApi notifications;

    @Mock
    ApplicationEventPublisher eventPublisher;

    private PredictionNotifier notifier() {
        return new PredictionNotifier(repository, fixturePort, liveMatchPort, notifications, eventPublisher,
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
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR, OTHER_BETTOR));
        scoreIs(1, 0);

        goalIsDetectedAndDelivered();

        List<PushMessage> sent = captureSent();
        assertThat(sent).extracting(PushMessage::userId)
                .containsExactlyInAnyOrder(BETTOR, OTHER_BETTOR);
    }

    @Test
    void nobodyBetSoNothingIsSentAndTheMatchIsNotEvenRead() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of());

        notifier().onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW));

        verify(eventPublisher, never()).publishEvent(any(FixtureGoalDetected.class));
        verify(fixturePort, never()).matchTruth(FIXTURE);
    }

    @Test
    void theProviderIsNotCalledWhileTheListenerStillHoldsItsTransaction() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR));
        scoreIs(1, 0);

        notifier().onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW));

        verify(notifications, never()).send(any());
        verify(eventPublisher).publishEvent(any(FixtureGoalDetected.class));
    }

    @Test
    void theMessageCarriesKeysAndArgumentsRatherThanReadyProse() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR));
        scoreIs(2, 1);
        when(fixturePort.listFixtures(List.of(FIXTURE))).thenReturn(List.of(new FixturePort.FixtureListItem(
                FIXTURE, 39L, NOW.atOffset(ZoneOffset.UTC), null, FixturePort.FixtureState.LIVE, 1,
                new FixturePort.TeamRef(1L, "Legia", "LEG", null),
                new FixturePort.TeamRef(2L, "Lech", "LPO", null),
                2, 1, null, null, null, null, null)));

        goalIsDetectedAndDelivered();

        PushMessage message = captureSent().getFirst();
        assertThat(message.category()).isEqualTo(com.fiply.notifications.PushCategory.MATCH_GOAL);
        assertThat(message.titleKey()).isEqualTo("push_goal_title");
        assertThat(message.bodyArgs())
                .as("the client renders the text from its own strings, so the backend ships no wording; "
                        + "the team names come last so builds that only read the score keep working")
                .containsExactly("2", "1", "Legia", "Lech");
        assertThat(message.data()).containsEntry("type", "SCORE_CHANGED")
                .containsEntry("fixtureId", "555");
    }

    @Test
    void aMatchWithoutAKnownScoreIsSkipped() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR));
        when(fixturePort.matchTruth(FIXTURE)).thenReturn(Optional.empty());

        notifier().onScoreChanged(new FixtureScoreChangedEvent(FIXTURE, NOW));

        verify(eventPublisher, never()).publishEvent(any(FixtureGoalDetected.class));
    }

    @Test
    void settlingTellsWinnersAndLosersApart() {
        notifier().onFixtureSettled(new FixtureSettled(FIXTURE, Map.of(
                BETTOR, new FixtureSettled.Settlement(4, false, 2, 3, false, false),
                OTHER_BETTOR, new FixtureSettled.Settlement(0, false, 0, 3, false, false))));

        List<PushMessage> sent = captureSent();
        PushMessage won = sent.stream().filter(m -> m.userId().equals(BETTOR)).findFirst().orElseThrow();
        PushMessage lost = sent.stream().filter(m -> m.userId().equals(OTHER_BETTOR)).findFirst().orElseThrow();

        assertThat(won.category()).isEqualTo(com.fiply.notifications.PushCategory.MATCH_RESULT);
        assertThat(won.titleKey()).isEqualTo("push_settled_won_title");
        assertThat(won.bodyArgs()).containsExactly("4");
        assertThat(lost.titleKey()).isEqualTo("push_settled_lost_title");
        assertThat(lost.bodyArgs()).isEmpty();
    }

    @Test
    void aCancelledMatchIsNotALostBet() {
        notifier().onFixtureSettled(new FixtureSettled(FIXTURE,
                Map.of(BETTOR, new FixtureSettled.Settlement(0, true, 0, 0, false, false))));

        assertThat(captureSent())
                .singleElement()
                .extracting(PushMessage::titleKey)
                .as("telling somebody they lost a bet on a game nobody played is simply untrue")
                .isEqualTo("push_settled_void_title");
    }

    @Test
    void aKickOffReachesEverybodyWhoBetWithTheTeamsNamed() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR, OTHER_BETTOR));
        when(fixturePort.listFixtures(List.of(FIXTURE))).thenReturn(List.of(new FixturePort.FixtureListItem(
                FIXTURE, 39L, NOW.atOffset(ZoneOffset.UTC), null, FixturePort.FixtureState.LIVE, 1,
                new FixturePort.TeamRef(1L, "Legia", "LEG", null),
                new FixturePort.TeamRef(2L, "Lech", "LPO", null),
                0, 0, null, null, null, null, null)));
        PredictionNotifier notifier = notifier();

        notifier.onKickedOff(new FixtureKickedOffEvent(FIXTURE, NOW));
        ArgumentCaptor<FixtureKickoffDetected> captor = ArgumentCaptor.forClass(FixtureKickoffDetected.class);
        verify(eventPublisher).publishEvent(captor.capture());
        notifier.onKickoffDetected(captor.getValue());

        List<PushMessage> sent = captureSent();
        assertThat(sent).extracting(PushMessage::userId).containsExactlyInAnyOrder(BETTOR, OTHER_BETTOR);
        assertThat(sent.getFirst().category()).isEqualTo(com.fiply.notifications.PushCategory.MATCH_START);
        assertThat(sent.getFirst().titleKey()).isEqualTo("push_kickoff_title");
        assertThat(sent.getFirst().bodyArgs()).containsExactly("Legia", "Lech");
    }

    @Test
    void aKickOffRetriedMinutesLaterIsNotPushed() {
        notifier().onKickedOff(new FixtureKickedOffEvent(FIXTURE, NOW.minusSeconds(600)));

        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void aPostponedMatchSaysTheBetsAreOnHoldRatherThanThatTheyWereSettled() {
        notifier().onPostponementDetected(new FixturePostponementDetected(FIXTURE, "Home", "Away", Set.of(BETTOR)));

        PushMessage message = captureSent().getFirst();
        assertThat(message.titleKey())
                .as("nothing is settled: the bets wait for a new date or for the result")
                .isEqualTo("push_postponed_title");
        assertThat(message.bodyKey()).isEqualTo("push_postponed_body");
        assertThat(message.data()).containsEntry("type", "FIXTURE_POSTPONED");
    }

    private void fixtureIs(int goalsHome, int goalsAway, Integer liveMinute) {
        when(fixturePort.listFixtures(List.of(FIXTURE))).thenReturn(List.of(new FixturePort.FixtureListItem(
                FIXTURE, 39L, NOW.atOffset(ZoneOffset.UTC), null, FixturePort.FixtureState.LIVE, liveMinute,
                new FixturePort.TeamRef(1L, "Legia", "LEG", null),
                new FixturePort.TeamRef(2L, "Lech", "LPO", null),
                goalsHome, goalsAway, null, null, null, null, null)));
    }

    private static FixtureEventInfo goal(int minute, Integer extra, String scorer, String detail, MatchPeriod period) {
        return new FixtureEventInfo(minute, extra, 1L, 9L, scorer, null, null, "Goal", detail, period);
    }

    private static PushText richTextTo(List<PushMessage> sent, UUID userId) {
        return sent.stream().filter(message -> message.userId().equals(userId)).findFirst().orElseThrow().richText();
    }

    @Test
    void theRichKickOffQuotesThePlayersOwnScorePick() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR, OTHER_BETTOR));
        when(repository.findScorePicks(FIXTURE)).thenReturn(List.of(new ScorePickRow(BETTOR, 2, 1)));
        fixtureIs(0, 0, 1);
        PredictionNotifier notifier = notifier();

        notifier.onKickedOff(new FixtureKickedOffEvent(FIXTURE, NOW));
        ArgumentCaptor<FixtureKickoffDetected> captor = ArgumentCaptor.forClass(FixtureKickoffDetected.class);
        verify(eventPublisher).publishEvent(captor.capture());
        notifier.onKickoffDetected(captor.getValue());

        List<PushMessage> sent = captureSent();
        assertThat(richTextTo(sent, BETTOR)).isEqualTo(PushText.of("push_v2_kickoff_title", List.of("Legia", "Lech"),
                "push_v2_kickoff_pick_body", List.of("2", "1")));
        assertThat(richTextTo(sent, OTHER_BETTOR))
                .as("a player who bet only on the scorer has no score to quote")
                .isEqualTo(PushText.of("push_v2_kickoff_title", List.of("Legia", "Lech"),
                        "push_v2_kickoff_body", List.of()));
        assertThat(sent).extracting(PushMessage::titleKey).containsOnly("push_kickoff_title");
    }

    @Test
    void theRichGoalNamesTheMinuteTheScorerAndThePenalty() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR));
        scoreIs(1, 1);
        fixtureIs(1, 1, 47);
        when(liveMatchPort.events(FIXTURE)).thenReturn(List.of(
                goal(12, null, "Nowak", "Normal Goal", MatchPeriod.FIRST_HALF),
                goal(30, null, "Nowak", "Missed Penalty", MatchPeriod.FIRST_HALF),
                goal(45, 2, "Kowalski", "Penalty", MatchPeriod.FIRST_HALF)));

        goalIsDetectedAndDelivered();

        PushMessage message = captureSent().getFirst();
        assertThat(message.richText()).isEqualTo(PushText.of("push_v2_goal_title", List.of("Legia", "1", "1", "Lech"),
                "push_v2_goal_penalty_body", List.of("45+2", "Kowalski")));
        assertThat(message.bodyArgs())
                .as("builds without the new keys keep getting exactly what they got before")
                .containsExactly("1", "1", "Legia", "Lech");
    }

    @Test
    void anOwnGoalHasItsOwnText() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR));
        scoreIs(0, 1);
        fixtureIs(0, 1, 20);
        when(liveMatchPort.events(FIXTURE)).thenReturn(List.of(
                goal(19, null, "Kowalski", "Own Goal", MatchPeriod.FIRST_HALF)));

        goalIsDetectedAndDelivered();

        assertThat(captureSent().getFirst().richText().bodyKey()).isEqualTo("push_v2_goal_own_body");
    }

    @Test
    void aGoalTheTimelineHasNotCaughtUpWithFallsBackToTheMatchMinute() {
        when(repository.findBettorsOfFixture(FIXTURE)).thenReturn(Set.of(BETTOR));
        scoreIs(2, 0);
        fixtureIs(2, 0, 67);
        when(liveMatchPort.events(FIXTURE)).thenReturn(List.of(
                goal(12, null, "Nowak", "Normal Goal", MatchPeriod.FIRST_HALF)));

        goalIsDetectedAndDelivered();

        assertThat(captureSent().getFirst().richText())
                .as("the last goal on the timeline is the first one, so naming its scorer would be wrong")
                .isEqualTo(PushText.of("push_v2_goal_title", List.of("Legia", "2", "0", "Lech"),
                        "push_v2_goal_minute_body", List.of("67")));
    }

    @Test
    void theRichSettlementShowsTheScoreAndTheHits() {
        fixtureIs(2, 1, null);
        UUID perfect = UUID.randomUUID();
        UUID corrected = UUID.randomUUID();
        UUID cancelled = UUID.randomUUID();

        notifier().onFixtureSettled(new FixtureSettled(FIXTURE, Map.of(
                BETTOR, new FixtureSettled.Settlement(4, false, 2, 3, false, false),
                OTHER_BETTOR, new FixtureSettled.Settlement(0, false, 0, 3, false, false),
                perfect, new FixtureSettled.Settlement(10, false, 4, 4, true, false),
                corrected, new FixtureSettled.Settlement(2, false, 1, 1, false, true),
                cancelled, new FixtureSettled.Settlement(0, true, 0, 0, false, false))));

        List<PushMessage> sent = captureSent();
        List<String> title = List.of("Legia", "2", "1", "Lech");
        assertThat(richTextTo(sent, BETTOR)).isEqualTo(
                PushText.of("push_v2_settled_title", title, "push_v2_settled_won_body", List.of("4", "2", "3")));
        assertThat(richTextTo(sent, OTHER_BETTOR)).isEqualTo(
                PushText.of("push_v2_settled_title", title, "push_v2_settled_lost_body", List.of()));
        assertThat(richTextTo(sent, perfect)).isEqualTo(
                PushText.of("push_v2_settled_title", title, "push_v2_settled_perfect_body", List.of("10")));
        assertThat(richTextTo(sent, corrected)).isEqualTo(PushText.of("push_v2_corrected_title", List.of(),
                "push_v2_corrected_body", List.of("Legia", "2", "1", "Lech", "2")));
        assertThat(richTextTo(sent, cancelled)).isEqualTo(PushText.of("push_v2_cancelled_title",
                List.of("Legia", "Lech"), "push_v2_cancelled_body", List.of("Legia", "Lech")));
        assertThat(sent.stream().filter(message -> message.userId().equals(corrected)).findFirst().orElseThrow()
                .titleKey())
                .as("builds without the new keys get a correction as they did before")
                .isEqualTo("push_settled_won_title");
    }

    @Test
    void aSettlementOfAMatchThatCannotBeFoundGoesOutWithTheOriginalTextOnly() {
        notifier().onFixtureSettled(new FixtureSettled(FIXTURE,
                Map.of(BETTOR, new FixtureSettled.Settlement(4, false, 1, 1, true, false))));

        PushMessage message = captureSent().getFirst();
        assertThat(message.richText()).isNull();
        assertThat(message.titleKey()).isEqualTo("push_settled_won_title");
    }

    @Test
    void theRichPostponementNamesTheTeams() {
        notifier().onPostponementDetected(new FixturePostponementDetected(FIXTURE, "Legia", "Lech", Set.of(BETTOR)));

        assertThat(captureSent().getFirst().richText()).isEqualTo(PushText.of("push_v2_postponed_title",
                List.of("Legia", "Lech"), "push_v2_postponed_body", List.of("Legia", "Lech")));
    }

    @Test
    void settlingNobodySendsNothing() {
        notifier().onFixtureSettled(new FixtureSettled(FIXTURE, Map.of()));

        verify(notifications, never()).send(any());
    }
}
