package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "One row of a competition table.")
public record StandingRow(
        @Schema(description = "Position in the table, 1-based") int rank,
        TeamInfo team,
        @Schema(description = "The provider's name for the table the row belongs to: \"Group A\" in a group stage, the competition's own name in a single-table league. Never null in practice, so count the distinct values rather than testing for null")
        @Nullable String groupLabel,
        int played,
        int win,
        int draw,
        int lose,
        int goalsFor,
        int goalsAgainst,
        int goalsDiff,
        int points,
        @Schema(description = "Recent results, newest last", example = "WWDLW") @Nullable String form,
        @Schema(description = "What the row's position wins or costs, so a table can be banded without "
                + "parsing prose. A domestic table uses CHAMPIONS_LEAGUE, EUROPA_LEAGUE, CONFERENCE_LEAGUE, "
                + "PROMOTION, RELEGATION or NONE. The league phase of a European competition uses its own "
                + "three instead, because its bands are stages of the same competition rather than entry "
                + "into another one: KNOCKOUT_DIRECT straight through, KNOCKOUT_PLAYOFF into the extra "
                + "round, ELIMINATED out. Those three are read from the provider's own wording, so a table "
                + "that words it differently falls back to ELIMINATED rather than guessing. A group stage "
                + "of a tournament uses the same KNOCKOUT_DIRECT and ELIMINATED, plus BEST_THIRD for a side "
                + "still in the race for a place among the best third-placed teams; once every side through "
                + "is in the knockout fixtures, a third reads KNOCKOUT_DIRECT or ELIMINATED. The provider's own "
                + "table ranking the third-placed teams is not served: every team appears once, in its group")
        QualificationZone zone,
        @Schema(description = "Raw API-Football zone description, kept for tooltips")
        @Nullable String description
) {
}
