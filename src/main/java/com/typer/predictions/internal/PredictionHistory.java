package com.typer.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Matches the player has bet on, newest kickoff first. Rows are the same match cards "
        + "the competition list uses, so the client renders both with one component.")
public record PredictionHistory(
        List<CompetitionFixture> rows,
        @Schema(description = "Pass back as \"cursor\" to get the next page; null on the last one")
        String nextCursor
) {
}
