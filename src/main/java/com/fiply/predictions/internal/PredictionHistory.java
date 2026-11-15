package com.fiply.predictions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "Match cards, newest kickoff first: the matches the player has bet on in a prediction "
        + "history, or every match of the competition season that has kicked off in /api/me/compare/{userId}/fixtures. "
        + "Rows are the same match cards the competition list uses, so the client renders both with one "
        + "component.")
public record PredictionHistory(
        List<CompetitionFixture> rows,
        @Schema(description = "Matches in the whole history, or in the part a filter keeps, not on this page - "
                + "the number the profile row "
                + "shows next to \"Prediction history\". Counts matches, so it matches what opening the "
                + "screen lists; the bet tally on the profile counts bets and is a different number",
                example = "128")
        long total,
        @Schema(description = "Pass back as \"cursor\" to get the next page; null on the last one")
        @Nullable String nextCursor
) {
}
