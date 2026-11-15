package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.LocalDate;

@Schema(description = "How far the current season has got: a share for the progress bar and the facts for the "
        + "line under it. The line itself is the client's to word, in its own language: numbered rounds read "
        + "\"25/38\", a knockout stage reads its round.")
public record SeasonProgress(
        @Schema(description = "Share of the season's fixtures already played or called off, 0..1", example = "0.66")
        double played,
        @Schema(description = "Numbered rounds played in full (a league's matchdays, a league or group phase's "
                + "rounds). Null for a season without numbered rounds", example = "25")
        @Nullable Integer roundsPlayed,
        @Schema(description = "Numbered rounds in the season, null without any", example = "38")
        @Nullable Integer roundsTotal,
        @Schema(description = "The knockout round under way once the season has reached one, or the last one "
                + "played when it is over. Null while the season plays numbered rounds")
        @Nullable KnockoutRound stage,
        @Schema(description = "The provider's own name for that round, for OTHER, which has no fixed place",
                example = "2nd Round")
        @Nullable String stageLabel,
        @Schema(description = "First day of the season as the provider dates it, usually its first matchday, "
                + "for a \"Start\" line; null when the provider gives none", example = "2026-08-15")
        @Nullable LocalDate startsOn,
        @Schema(description = "Last day of the season, null when the provider gives none", example = "2027-05-30")
        @Nullable LocalDate endsOn
) {
}
