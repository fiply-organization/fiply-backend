package com.fiply.predictions.internal;

import com.fiply.football.FixtureDetailView;
import com.fiply.football.FixtureEventInfo;
import com.fiply.football.FixtureStatistics;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "The parts of the match screen that move while the match is played, in one read.")
public record LiveFixture(
        @Schema(description = "As GET /api/fixtures/{id}") FixtureDetailView fixture,
        @Schema(description = "As GET /api/fixtures/{id}/events") List<FixtureEventInfo> events,
        @Schema(description = "As GET /api/fixtures/{id}/stats") FixtureStatistics stats,
        @Schema(description = "As GET /api/fixtures/{fixtureId}/predictions/distribution")
        PredictionDistribution distribution
) {
}
