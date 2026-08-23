package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A team offered by the season-market picker, with the table position used as its subtitle.")
public record TeamCandidate(
        @Schema(description = "Team apiId") long apiId,
        String name,
        @Schema(description = "Short code shown on match cards", example = "FCB") String code,
        String logo,
        @Schema(description = "Position in the current table, null for competitions without one (cups)")
        Integer seasonRank,
        @Schema(description = "Season the position belongs to, for the picker subtitle", example = "26/27")
        String seasonLabel
) {
}
