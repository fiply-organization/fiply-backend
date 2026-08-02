package com.typer.predictions.internal;

import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushCategory;
import com.typer.notifications.PushMessage;
import com.typer.predictions.internal.domain.UserPrediction;
import com.typer.predictions.internal.domain.UserPredictionRepository;
import com.typer.predictions.internal.port.FixturePort;
import com.typer.shared.events.FixtureScoreChangedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
class PredictionNotifier {

    private static final String GOAL_TITLE_KEY = "push.goal.title";
    private static final String GOAL_BODY_KEY = "push.goal.body";
    private static final String SETTLED_WON_TITLE_KEY = "push.settled.won.title";
    private static final String SETTLED_WON_BODY_KEY = "push.settled.won.body";
    private static final String SETTLED_LOST_TITLE_KEY = "push.settled.lost.title";
    private static final String SETTLED_LOST_BODY_KEY = "push.settled.lost.body";

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final NotificationsApi notifications;

    @ApplicationModuleListener
    void onScoreChanged(FixtureScoreChangedEvent event) {
        long fixtureApiId = event.fixtureApiId();
        Set<UUID> bettors = bettorsOf(fixtureApiId);
        if (bettors.isEmpty()) {
            return;
        }
        FixturePort.MatchTruth truth = fixturePort.matchTruth(fixtureApiId).orElse(null);
        if (truth == null || truth.goalsHome() == null || truth.goalsAway() == null) {
            return;
        }
        String home = String.valueOf(truth.goalsHome());
        String away = String.valueOf(truth.goalsAway());
        List<PushMessage> messages = bettors.stream()
                .map(userId -> PushMessage.to(userId, PushCategory.MATCH_GOAL, GOAL_TITLE_KEY, GOAL_BODY_KEY, List.of(home, away),
                        Map.of("type", "SCORE_CHANGED",
                                "fixtureId", String.valueOf(fixtureApiId),
                                "goalsHome", home,
                                "goalsAway", away)))
                .toList();
        notifications.send(messages);
    }

    void settled(long fixtureApiId, Map<UUID, Integer> pointsByUser) {
        if (pointsByUser.isEmpty()) {
            return;
        }
        List<PushMessage> messages = pointsByUser.entrySet().stream()
                .map(entry -> toSettledMessage(fixtureApiId, entry.getKey(), entry.getValue()))
                .toList();
        notifications.send(messages);
    }

    private static PushMessage toSettledMessage(long fixtureApiId, UUID userId, int points) {
        boolean won = points > 0;
        return PushMessage.to(
                userId,
                PushCategory.MATCH_RESULT,
                won ? SETTLED_WON_TITLE_KEY : SETTLED_LOST_TITLE_KEY,
                won ? SETTLED_WON_BODY_KEY : SETTLED_LOST_BODY_KEY,
                won ? List.of(String.valueOf(points)) : List.of(),
                Map.of("type", "FIXTURE_SETTLED",
                        "fixtureId", String.valueOf(fixtureApiId),
                        "points", String.valueOf(points)));
    }

    private Set<UUID> bettorsOf(long fixtureApiId) {
        return repository.findByFixtureApiId(fixtureApiId).stream()
                .map(UserPrediction::getUserId)
                .collect(Collectors.toSet());
    }
}
