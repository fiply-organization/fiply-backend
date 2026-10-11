package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Fixture count of a competition on the requested day, after the list filter has been applied.")
public record CompetitionDayCount(
        @Schema(description = "Competition apiId") long leagueApiId,
        @Schema(description = "Number of fixtures matching the filter that day") int matchCount
) {
}
