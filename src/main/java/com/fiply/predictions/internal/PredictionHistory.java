package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Matches the player has bet on, newest kickoff first. Rows are the same match cards "
        + "the competition list uses, so the client renders both with one component.")
public record PredictionHistory(
        List<CompetitionFixture> rows,
        @Schema(description = "Matches in the whole history, or in the part a filter keeps, not on this page - "
                + "the number the profile row "
                + "shows next to \"Prediction history\". Counts matches, so it matches what opening the "
                + "screen lists; the bet tally on the profile counts bets and is a different number",
                example = "128")
        long total,
        @Schema(description = "Pass back as \"cursor\" to get the next page; null on the last one")
        String nextCursor
) {
}
