package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Fixture count of a competition on the requested day.")
public record CompetitionDayCount(
        @Schema(description = "Competition apiId") long leagueApiId,
        @Schema(description = "Number of fixtures kicking off that day") int matchCount
) {
}
