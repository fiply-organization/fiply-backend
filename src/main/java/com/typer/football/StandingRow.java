package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One row of a competition table.")
public record StandingRow(
        @Schema(description = "Position in the table, 1-based") int rank,
        TeamInfo team,
        @Schema(description = "Group name for competitions played in groups, null for single-table leagues")
        String groupLabel,
        int played,
        int win,
        int draw,
        int lose,
        int goalsFor,
        int goalsAgainst,
        int goalsDiff,
        int points,
        @Schema(description = "Recent results, newest last", example = "WWDLW") String form,
        @Schema(description = "CHAMPIONS_LEAGUE/EUROPA_LEAGUE/CONFERENCE_LEAGUE/PROMOTION/RELEGATION/NONE")
        QualificationZone zone,
        @Schema(description = "Raw API-Football zone description, kept for tooltips")
        String description
) {
}
