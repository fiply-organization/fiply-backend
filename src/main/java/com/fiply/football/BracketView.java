package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "The knockout phase of a competition's current season, in full: every round we know "
        + "about, earliest first, with the ties inside it and the edges between them. Rounds appear as soon "
        + "as their fixtures exist, so a round nobody has drawn yet is simply absent - which is the honest "
        + "answer for a domestic cup, where the pairings are drawn one round at a time. Where a draw fixes "
        + "the path to the final (the UEFA competitions from the round of 16), every round from there on "
        + "is present at once, the unplayed ones as ties not drawn yet, and its ties are in bracket order: "
        + "the winners of the first two meet in the next round, then of the next two. Empty rounds for a "
        + "competition that plays no knockout at all; CompetitionInfo.hasKnockout says so up front.")
public record BracketView(
        @Schema(description = "Competition apiId") long competitionId,
        @Schema(description = "Year of the season shown: the one asked for, otherwise the current one, null "
                + "when no season is marked current") @Nullable Integer seasonYear,
        @Schema(description = "26/27 for cross-year seasons, 2026 for calendar-year ones") @Nullable String seasonLabel,
        List<BracketRound> rounds
) {
}
