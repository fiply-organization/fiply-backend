package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A squad player, ranked as a scorer/assist quick-pick candidate.")
public record PlayerCandidate(
        @Schema(description = "Player apiId") long apiId,
        String name,
        @Schema(description = "Position, e.g. Attacker/Midfielder/Defender/Goalkeeper") String position,
        Integer shirtNumber,
        String photo,
        @Schema(description = "apiId of the player's team") long teamApiId,
        @Schema(description = "Goals scored this season; null when the provider reported nothing for "
                + "this player, which is not the same as zero") Integer seasonGoals,
        @Schema(description = "Assists this season; null when the provider reported nothing for this "
                + "player") Integer seasonAssists,
        @Schema(description = "Clean sheets this season, counted from our own line-ups, so 0 is a measured zero "
                + "and never stands for unknown") int seasonCleanSheets,
        @Schema(description = "Season the numbers above belong to, for the picker subtitle",
                example = "26/27") String seasonLabel
) {
}
