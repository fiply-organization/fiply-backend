package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.Set;

@Schema(description = "How a finished season ended: who won it, who came second, who went down, who topped "
        + "and propped up a league phase where there is one, and who topped each player board. A single "
        + "field is null and a set is empty when the data never arrived for that season.")
public record SeasonOutcome(
        long leagueApiId,
        int year,
        Long winnerTeamApiId,
        Long runnerUpTeamApiId,
        @Schema(description = "Every side relegated directly: the rows of the relegation zone that share the "
                + "last side's description. A relegation play-off spot is described differently and is left "
                + "out, because the table cannot say how the play-off went")
        Set<Long> relegatedTeamApiIds,
        Long leaguePhaseWinnerTeamApiId,
        Long leaguePhaseLastTeamApiId,
        @Schema(description = "Every player level at the top, not one picked out by a tie-break")
        Set<Long> topScorerApiIds,
        Set<Long> topAssistsApiIds,
        Set<Long> mostCleanSheetsGoalkeeperApiIds,
        Set<Long> mostCleanSheetsDefenderApiIds,
        boolean decidedByFinal,
        @Schema(description = "Day of the season's last match, or its end date when that is later")
        LocalDate lastMatchDay
) {
}
