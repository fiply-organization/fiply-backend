package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "A team offered by the season-market picker, with the table position used as its subtitle.")
public record TeamCandidate(
        @Schema(description = "Team apiId") long apiId,
        String name,
        @Schema(description = "Short code shown on match cards", example = "FCB") @Nullable String code,
        @Nullable String logo,
        @Schema(description = "Position in the current table, null for competitions without one (cups)")
        @Nullable Integer seasonRank,
        @Schema(description = "Season the position belongs to, for the picker subtitle", example = "26/27")
        @Nullable String seasonLabel,
        @Schema(description = "The previous season or edition of this competition, \"25/26\" for a club "
                + "season and \"2022\" for a national-team tournament. Null when we hold no previous season",
                example = "25/26")
        @Nullable String previousSeasonLabel,
        @Schema(description = "How this team did in the previous season or edition, the picker's line. Null "
                + "while previousSeasonLabel is set means the team was not in it: \"Beniaminek\" in a league, "
                + "\"Brak w sezonie 25/26\" or \"Brak w 2022\" elsewhere")
        @Nullable PastResult previousSeason
) {

    @Schema(name = "TeamPastResult", description = "Where a team finished in the previous season or edition.")
    public record PastResult(
            @Schema(description = "Place in that season's table: the league table, the league phase of a "
                    + "European competition, a tournament team's group. Null when it had none") @Nullable Integer place,
            @Schema(description = "The furthest stage reached: QUALIFYING for a team out before the table stage, "
                    + "REGULAR_SEASON, GROUP_STAGE or LEAGUE_PHASE for a team out at the table stage, otherwise a "
                    + "KnockoutRound code (PLAY_OFF, ROUND_OF_16, QUARTER_FINALS, SEMI_FINALS, FINAL, OTHER for an "
                    + "early domestic cup round)", example = "FINAL")
            @Nullable String stage,
            @Schema(description = "The provider's name of the round, only with stage OTHER or QUALIFYING",
                    example = "2nd Round")
            @Nullable String stageLabel,
            @Schema(description = "1 for the winner of the final, 2 for its loser, 3 and 4 from a third-place "
                    + "match; null for everybody else") @Nullable Integer finalPlace
    ) {
    }
}
