package com.typer.predictions.internal;

import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushCategory;
import com.typer.notifications.PushMessage;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.events.FixtureKickedOffEvent;
import com.typer.shared.events.FixtureScoreChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class PredictionNotifier {

    private static final String KICKOFF_TITLE_KEY = "push.kickoff.title";
    private static final String KICKOFF_BODY_KEY = "push.kickoff.body";
    private static final String GOAL_TITLE_KEY = "push.goal.title";
    private static final String GOAL_BODY_KEY = "push.goal.body";
    private static final String SETTLED_WON_TITLE_KEY = "push.settled.won.title";
    private static final String SETTLED_WON_BODY_KEY = "push.settled.won.body";
    private static final String SETTLED_LOST_TITLE_KEY = "push.settled.lost.title";
    private static final String SETTLED_LOST_BODY_KEY = "push.settled.lost.body";
    private static final String SETTLED_VOID_TITLE_KEY = "push.settled.void.title";
    private static final String SETTLED_VOID_BODY_KEY = "push.settled.void.body";
    private static final String POSTPONED_TITLE_KEY = "push.postponed.title";
    private static final String POSTPONED_BODY_KEY = "push.postponed.body";
    private static final Duration LIVE_PUSH_DEADLINE = Duration.ofMinutes(3);

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final NotificationsApi notifications;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @ApplicationModuleListener
    void onScoreChanged(FixtureScoreChangedEvent event) {
        if (event.occurredAt().plus(LIVE_PUSH_DEADLINE).isBefore(clock.instant())) {
            return;
        }
        long fixtureApiId = event.fixtureApiId();
        Set<UUID> bettors = bettorsOf(fixtureApiId);
        if (bettors.isEmpty()) {
            return;
        }
        FixturePort.MatchTruth truth = fixturePort.matchTruth(fixtureApiId).orElse(null);
        if (truth == null || truth.goalsHome() == null || truth.goalsAway() == null) {
            return;
        }
        eventPublisher.publishEvent(new FixtureGoalDetected(fixtureApiId,
                String.valueOf(truth.goalsHome()), String.valueOf(truth.goalsAway()), bettors));
    }

    @ApplicationModuleListener
    void onKickedOff(FixtureKickedOffEvent event) {
        if (event.occurredAt().plus(LIVE_PUSH_DEADLINE).isBefore(clock.instant())) {
            return;
        }
        long fixtureApiId = event.fixtureApiId();
        Set<UUID> bettors = bettorsOf(fixtureApiId);
        if (bettors.isEmpty()) {
            return;
        }
        fixturePort.listFixtures(List.of(fixtureApiId)).stream().findFirst().ifPresent(fixture ->
                eventPublisher.publishEvent(new FixtureKickoffDetected(fixtureApiId,
                        teamName(fixture.home()), teamName(fixture.away()), bettors)));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onKickoffDetected(FixtureKickoffDetected event) {
        List<PushMessage> messages = event.bettors().stream()
                .map(userId -> PushMessage.to(userId, PushCategory.MATCH_START, KICKOFF_TITLE_KEY, KICKOFF_BODY_KEY,
                        List.of(event.homeTeam(), event.awayTeam()),
                        Map.of("type", "KICKED_OFF",
                                "fixtureId", String.valueOf(event.fixtureApiId()))))
                .toList();
        notifications.send(messages);
    }

    private static String teamName(FixturePort.TeamRef team) {
        return team == null || team.name() == null ? "" : team.name();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onGoalDetected(FixtureGoalDetected event) {
        List<PushMessage> messages = event.bettors().stream()
                .map(userId -> PushMessage.to(userId, PushCategory.MATCH_GOAL, GOAL_TITLE_KEY, GOAL_BODY_KEY,
                        List.of(event.goalsHome(), event.goalsAway()),
                        Map.of("type", "SCORE_CHANGED",
                                "fixtureId", String.valueOf(event.fixtureApiId()),
                                "goalsHome", event.goalsHome(),
                                "goalsAway", event.goalsAway())))
                .toList();
        notifications.send(messages);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onPostponementDetected(FixturePostponementDetected event) {
        List<PushMessage> messages = event.bettors().stream()
                .map(userId -> PushMessage.to(userId, PushCategory.MATCH_RESULT, POSTPONED_TITLE_KEY,
                        POSTPONED_BODY_KEY, List.of(event.homeTeam(), event.awayTeam()),
                        Map.of("type", "FIXTURE_POSTPONED",
                                "fixtureId", String.valueOf(event.fixtureApiId()))))
                .toList();
        notifications.send(messages);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onFixtureSettled(FixtureSettled event) {
        if (event.byUser().isEmpty()) {
            return;
        }
        List<PushMessage> messages = event.byUser().entrySet().stream()
                .map(entry -> toSettledMessage(event.fixtureApiId(), entry.getKey(), entry.getValue()))
                .toList();
        notifications.send(messages);
    }

    private static PushMessage toSettledMessage(long fixtureApiId, UUID userId,
                                                FixtureSettled.Settlement settlement) {
        int points = settlement.points();
        String titleKey = settledTitleKey(settlement);
        String bodyKey = settledBodyKey(settlement);
        return PushMessage.to(
                userId,
                PushCategory.MATCH_RESULT,
                titleKey,
                bodyKey,
                points > 0 ? List.of(String.valueOf(points)) : List.of(),
                Map.of("type", "FIXTURE_SETTLED",
                        "fixtureId", String.valueOf(fixtureApiId),
                        "points", String.valueOf(points)));
    }

    private static String settledTitleKey(FixtureSettled.Settlement settlement) {
        if (settlement.everythingVoided()) {
            return SETTLED_VOID_TITLE_KEY;
        }
        return settlement.points() > 0 ? SETTLED_WON_TITLE_KEY : SETTLED_LOST_TITLE_KEY;
    }

    private static String settledBodyKey(FixtureSettled.Settlement settlement) {
        if (settlement.everythingVoided()) {
            return SETTLED_VOID_BODY_KEY;
        }
        return settlement.points() > 0 ? SETTLED_WON_BODY_KEY : SETTLED_LOST_BODY_KEY;
    }

    private Set<UUID> bettorsOf(long fixtureApiId) {
        return repository.findByFixtureApiId(fixtureApiId).stream()
                .map(UserPrediction::getUserId)
                .collect(Collectors.toSet());
    }
}
