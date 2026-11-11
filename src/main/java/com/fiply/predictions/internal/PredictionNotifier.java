package com.fiply.predictions.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import com.fiply.predictions.internal.domain.ScorePickRow;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.predictions.internal.port.LiveMatchPort;
import com.fiply.shared.events.FixtureKickedOffEvent;
import com.fiply.shared.events.FixtureScoreChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Component
@RequiredArgsConstructor
class PredictionNotifier {

    private static final String KICKOFF_TITLE_KEY = "push_kickoff_title";
    private static final String KICKOFF_BODY_KEY = "push_kickoff_body";
    private static final String GOAL_TITLE_KEY = "push_goal_title";
    private static final String GOAL_BODY_KEY = "push_goal_body";
    private static final String SETTLED_WON_KEY = "push_settled_won";
    private static final String SETTLED_LOST_KEY = "push_settled_lost";
    private static final String SETTLED_VOID_KEY = "push_settled_void";
    private static final String POSTPONED_TITLE_KEY = "push_postponed_title";
    private static final String POSTPONED_BODY_KEY = "push_postponed_body";
    private static final Duration LIVE_PUSH_DEADLINE = Duration.ofMinutes(3);

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final LiveMatchPort liveMatchPort;
    private final NotificationsApi notifications;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @ApplicationModuleListener
    void onScoreChanged(FixtureScoreChangedEvent event) {
        long fixtureApiId = event.fixtureApiId();
        Set<UUID> bettors = liveBettorsOf(fixtureApiId, event.occurredAt());
        if (bettors.isEmpty()) {
            return;
        }
        FixturePort.MatchTruth truth = fixturePort.matchTruth(fixtureApiId).orElse(null);
        if (truth == null || truth.goalsHome() == null || truth.goalsAway() == null) {
            return;
        }
        Optional<FixturePort.FixtureListItem> fixture = fixturePort.listFixtures(List.of(fixtureApiId)).stream()
                .findFirst();
        int goalsOnTheBoard = truth.goalsHome() + truth.goalsAway();
        GoalMoment goal = GoalMoment.latest(liveMatchPort.events(fixtureApiId), goalsOnTheBoard)
                .or(() -> fixture.flatMap(item -> GoalMoment.minuteOnly(item.liveMinute(), item.liveExtraMinute())))
                .orElse(null);
        eventPublisher.publishEvent(new FixtureGoalDetected(fixtureApiId,
                String.valueOf(truth.goalsHome()), String.valueOf(truth.goalsAway()),
                fixture.map(item -> teamName(item.home())).orElse(""),
                fixture.map(item -> teamName(item.away())).orElse(""),
                bettors, goal));
    }

    @ApplicationModuleListener
    void onKickedOff(FixtureKickedOffEvent event) {
        long fixtureApiId = event.fixtureApiId();
        Set<UUID> bettors = liveBettorsOf(fixtureApiId, event.occurredAt());
        if (bettors.isEmpty()) {
            return;
        }
        fixturePort.listFixtures(List.of(fixtureApiId)).stream().findFirst().ifPresent(fixture ->
                eventPublisher.publishEvent(new FixtureKickoffDetected(fixtureApiId,
                        teamName(fixture.home()), teamName(fixture.away()), bettors,
                        scorePicksOf(fixtureApiId))));
    }

    private Map<UUID, FixtureKickoffDetected.ScorePick> scorePicksOf(long fixtureApiId) {
        Map<UUID, FixtureKickoffDetected.ScorePick> picks = new HashMap<>();
        for (ScorePickRow row : repository.findScorePicks(fixtureApiId)) {
            picks.put(row.userId(), new FixtureKickoffDetected.ScorePick(row.home(), row.away()));
        }
        return picks;
    }

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onKickoffDetected(FixtureKickoffDetected event) {
        Map<String, String> data = Map.of("type", "KICKED_OFF", "fixtureId", String.valueOf(event.fixtureApiId()));
        notifications.send(event.bettors().stream()
                .map(userId -> PushMessage.to(userId, PushCategory.MATCH_START, KICKOFF_TITLE_KEY, KICKOFF_BODY_KEY,
                                List.of(event.homeTeam(), event.awayTeam()), data)
                        .withRichText(RichPushTexts.kickoff(event.homeTeam(), event.awayTeam(),
                                event.scorePicks().get(userId))))
                .toList());
    }

    private static String teamName(FixturePort.TeamRef team) {
        return team == null || team.name() == null ? "" : team.name();
    }

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onGoalDetected(FixtureGoalDetected event) {
        sendToEach(event.bettors(), PushCategory.MATCH_GOAL, GOAL_TITLE_KEY, GOAL_BODY_KEY,
                List.of(event.goalsHome(), event.goalsAway(), event.homeTeam(), event.awayTeam()),
                Map.of("type", "SCORE_CHANGED",
                        "fixtureId", String.valueOf(event.fixtureApiId()),
                        "goalsHome", event.goalsHome(),
                        "goalsAway", event.goalsAway()),
                RichPushTexts.goal(event.homeTeam(), event.goalsHome(), event.goalsAway(), event.awayTeam(),
                        event.goal()));
    }

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onPostponementDetected(FixturePostponementDetected event) {
        sendToEach(event.bettors(), PushCategory.MATCH_RESULT, POSTPONED_TITLE_KEY, POSTPONED_BODY_KEY,
                List.of(event.homeTeam(), event.awayTeam()),
                Map.of("type", "FIXTURE_POSTPONED", "fixtureId", String.valueOf(event.fixtureApiId())),
                RichPushTexts.postponed(event.homeTeam(), event.awayTeam()));
    }

    private void sendToEach(Collection<UUID> recipients, PushCategory category, String titleKey, String bodyKey,
                            List<String> bodyArgs, Map<String, String> data, PushText richText) {
        notifications.send(recipients.stream()
                .map(userId -> PushMessage.to(userId, category, titleKey, bodyKey, bodyArgs, data)
                        .withRichText(richText))
                .toList());
    }

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onFixtureSettled(FixtureSettled event) {
        if (event.byUser().isEmpty()) {
            return;
        }
        Optional<FixturePort.FixtureListItem> fixture = fixturePort.listFixtures(List.of(event.fixtureApiId()))
                .stream().findFirst();
        Function<FixtureSettled.Settlement, PushText> richText = settlement -> fixture
                .map(item -> RichPushTexts.settled(teamName(item.home()), item.goalsHome(), item.goalsAway(),
                        teamName(item.away()), settlement))
                .orElse(null);
        List<PushMessage> messages = event.byUser().entrySet().stream()
                .map(entry -> toSettledMessage(event.fixtureApiId(), entry.getKey(), entry.getValue())
                        .withRichText(richText.apply(entry.getValue())))
                .toList();
        notifications.send(messages);
    }

    private static PushMessage toSettledMessage(long fixtureApiId, UUID userId,
                                                FixtureSettled.Settlement settlement) {
        int points = settlement.points();
        String key = settledKey(settlement);
        return PushMessage.to(
                userId,
                PushCategory.MATCH_RESULT,
                key + "_title",
                key + "_body",
                points > 0 ? List.of(String.valueOf(points)) : List.of(),
                Map.of("type", "FIXTURE_SETTLED",
                        "fixtureId", String.valueOf(fixtureApiId),
                        "points", String.valueOf(points)));
    }

    private static String settledKey(FixtureSettled.Settlement settlement) {
        if (settlement.everythingVoided()) {
            return SETTLED_VOID_KEY;
        }
        return settlement.points() > 0 ? SETTLED_WON_KEY : SETTLED_LOST_KEY;
    }

    private Set<UUID> liveBettorsOf(long fixtureApiId, Instant occurredAt) {
        if (occurredAt.plus(LIVE_PUSH_DEADLINE).isBefore(clock.instant())) {
            return Set.of();
        }
        return repository.findBettorsOfFixture(fixtureApiId);
    }
}
