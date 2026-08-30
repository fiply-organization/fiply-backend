package com.typer.groups.internal.web;

import com.typer.groups.internal.domain.RulesetValues;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "What a hit is worth in this group. Every field is required: the rules are replaced "
        + "wholesale, so a half-filled body cannot leave the group scoring by a mix of old and new. "
        + "A miss is always zero, which is why nothing here may be negative.")
record SaveScoringRulesRequest(
        @Schema(description = "Both goals right", example = "3")
        @NotNull @Min(0) @Max(100) Integer exactScore,
        @Schema(description = "Only the winner or the draw right, not the goals", example = "1")
        @NotNull @Min(0) @Max(100) Integer winner,
        @Schema(description = "Scorer bet hit", example = "1")
        @NotNull @Min(0) @Max(100) Integer scorer,
        @Schema(description = "Assist bet hit", example = "1")
        @NotNull @Min(0) @Max(100) Integer assist,
        @Schema(description = "Cards bucket right", example = "1")
        @NotNull @Min(0) @Max(100) Integer cards,
        @Schema(description = "Season-long market hit", example = "5")
        @NotNull @Min(0) @Max(100) Integer seasonMarket
) {

    RulesetValues toValues() {
        return new RulesetValues(exactScore, winner, scorer, assist, cards, seasonMarket);
    }
}
