package com.fiply.football.internal;

import com.fiply.football.internal.domain.Fixture;
import com.fiply.football.internal.domain.FixtureEventRepository;
import com.fiply.football.internal.domain.FixtureRepository;
import com.fiply.football.FixtureStatus;
import com.fiply.football.internal.sync.ResultSignatureCalculator;
import com.fiply.shared.events.AdminActionEvent;
import com.fiply.shared.events.FixtureResultCorrectedEvent;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class FixtureResultOverrides {

    private final FixtureRepository fixtureRepository;
    private final FixtureEventRepository eventRepository;
    private final ResultSignatureCalculator signatureCalculator;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ResultView view(long fixtureApiId) {
        return toView(fixture(fixtureApiId));
    }

    @Transactional
    public ResultView override(UUID adminId, long fixtureApiId, int home, int away) {
        Fixture fixture = fixture(fixtureApiId);
        if (fixture.getStatus() != FixtureStatus.FINISHED || !fixture.finishAnnounced()) {
            throw new ResultNotOverridableException(fixtureApiId);
        }
        fixture.overrideResult(home, away);
        settleAgain(fixture);
        eventPublisher.publishEvent(AdminActionEvent.of(adminId, "OVERRIDE_RESULT", "FIXTURE", fixtureApiId,
                home + ":" + away + " (provider " + fixture.providerFulltimeHome() + ":"
                        + fixture.providerFulltimeAway() + ")", OffsetDateTime.now(clock)));
        log.info("Admin {} set the result of fixture apiId={} to {}:{}", adminId, fixtureApiId, home, away);
        return toView(fixture);
    }

    @Transactional
    public ResultView clear(UUID adminId, long fixtureApiId) {
        Fixture fixture = fixture(fixtureApiId);
        if (!fixture.resultOverridden()) {
            return toView(fixture);
        }
        fixture.clearResultOverride();
        settleAgain(fixture);
        eventPublisher.publishEvent(AdminActionEvent.of(adminId, "CLEAR_RESULT_OVERRIDE", "FIXTURE", fixtureApiId,
                null, OffsetDateTime.now(clock)));
        log.info("Admin {} put fixture apiId={} back on the provider's result", adminId, fixtureApiId);
        return toView(fixture);
    }

    private void settleAgain(Fixture fixture) {
        Integer home = fixture.getFulltimeHome() != null ? fixture.getFulltimeHome() : fixture.getGoalsHome();
        Integer away = fixture.getFulltimeAway() != null ? fixture.getFulltimeAway() : fixture.getGoalsAway();
        String signature = signatureCalculator.compute(home, away, eventRepository.findByFixture(fixture));
        if (fixture.finishAnnounced() && !signature.equals(fixture.getResultSignature())) {
            fixture.applyCorrectedSignature(signature);
            eventPublisher.publishEvent(new FixtureResultCorrectedEvent(fixture.getApiId(), Instant.now(clock)));
        }
    }

    private Fixture fixture(long fixtureApiId) {
        return fixtureRepository.findByApiId(fixtureApiId)
                .orElseThrow(() -> new FixtureResultNotFoundException(fixtureApiId));
    }

    private static ResultView toView(Fixture fixture) {
        return new ResultView(fixture.getApiId(), fixture.getStatus(), fixture.getFulltimeHome(),
                fixture.getFulltimeAway(), fixture.resultOverridden(), fixture.providerFulltimeHome(),
                fixture.providerFulltimeAway());
    }

    @Schema(name = "AdminFixtureResult", description = "The 90-minute result settlement uses, and where it comes from.")
    public record ResultView(
            long fixtureApiId,
            FixtureStatus status,
            @Schema(description = "Home goals after 90 minutes as settled; null when not known") @Nullable Integer home,
            @Schema(description = "Away goals after 90 minutes as settled; null when not known") @Nullable Integer away,
            @Schema(description = "True while an admin's result stands in for the provider's") boolean overridden,
            @Schema(description = "Home goals after 90 minutes as the provider reports them") @Nullable
            Integer providerHome,
            @Schema(description = "Away goals after 90 minutes as the provider reports them") @Nullable
            Integer providerAway
    ) {
    }
}
