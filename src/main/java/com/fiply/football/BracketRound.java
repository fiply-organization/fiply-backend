package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "One round of the knockout phase, with every tie it holds.")
public record BracketRound(
        @Schema(description = "Round we can name, so a client can label it in its own language. OTHER for "
                + "the early rounds of a domestic cup, which have no fixed rung on the ladder") KnockoutRound code,
        @Schema(description = "The provider's own wording, the only thing to fall back on when code is OTHER. "
                + "A round that has no fixtures yet carries the provider's usual English name for it",
                example = "Round of 32") @Nullable String label,
        @Schema(description = "Position in the sequence, zero first. Counted from when the round is actually "
                + "played rather than from its name, because a cup's early rounds do not fit any ladder")
        int order,
        List<BracketTie> ties
) {
}
