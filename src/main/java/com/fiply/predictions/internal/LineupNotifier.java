package com.fiply.predictions.internal;

import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.predictions.internal.port.FixturePort;
import com.fiply.shared.events.FixtureLineupsAnnouncedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class LineupNotifier {

    private static final String TITLE_KEY = "push_lineups_title";
    private static final String BODY_KEY = "push_lineups_body";

    private final UserPredictionRepository repository;
    private final FixturePort fixturePort;
    private final PredictionLock predictionLock;
    private final NotificationsApi notifications;
    private final ApplicationEventPublisher eventPublisher;

    @ApplicationModuleListener
    void onLineupsAnnounced(FixtureLineupsAnnouncedEvent event) {
        long fixtureApiId = event.fixtureApiId();
        boolean stillOpen = fixturePort.find(fixtureApiId)
                .map(fixture -> !predictionLock.isLocked(fixture))
                .orElse(false);
        if (!stillOpen) {
            return;
        }
        Set<UUID> bettors = repository.findBettorsOfFixture(fixtureApiId);
        if (bettors.isEmpty()) {
            return;
        }
        fixturePort.listFixtures(List.of(fixtureApiId)).stream().findFirst().ifPresent(fixture ->
                eventPublisher.publishEvent(new FixtureLineupsDetected(fixtureApiId,
                        teamName(fixture.home()), teamName(fixture.away()), bettors)));
    }

    @Async("pushExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void onLineupsDetected(FixtureLineupsDetected event) {
        Map<String, String> data = Map.of("type", "LINEUPS_ANNOUNCED",
                "fixtureId", String.valueOf(event.fixtureApiId()));
        PushText richText = RichPushTexts.lineups(event.homeTeam(), event.awayTeam());
        notifications.send(event.bettors().stream()
                .map(userId -> PushMessage.to(userId, PushCategory.MATCH_LINEUPS, TITLE_KEY, BODY_KEY,
                                List.of(event.homeTeam(), event.awayTeam()), data)
                        .withRichText(richText))
                .toList());
    }

    private static String teamName(FixturePort.TeamRef team) {
        return team == null || team.name() == null ? "" : team.name();
    }
}
