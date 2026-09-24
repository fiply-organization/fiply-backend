package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "How a finished season ended: who won it, who came second, who came last, who topped "
        + "and propped up a league phase where there is one, and who topped each player board. Any field is "
        + "null when the data never arrived for that season.")
public record SeasonOutcome(
        long leagueApiId,
        int year,
        Long winnerTeamApiId,
        Long runnerUpTeamApiId,
        Long worstTeamApiId,
        Long leaguePhaseWinnerTeamApiId,
        Long leaguePhaseLastTeamApiId,
        Long topScorerApiId,
        Long topAssistsApiId,
        Long mostCleanSheetsGoalkeeperApiId,
        Long mostCleanSheetsDefenderApiId,
        boolean decidedByFinal
) {
}
