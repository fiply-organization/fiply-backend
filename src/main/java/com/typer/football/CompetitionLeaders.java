package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Season leaderboards of a competition, five rows each.")
public record CompetitionLeaders(
        List<PlayerLeader> topScorers,
        List<PlayerLeader> topAssists,
        @Schema(description = "Goalkeepers with the most clean sheets, counted from our own line-ups")
        List<PlayerLeader> topCleanSheetsGoalkeepers,
        @Schema(description = "Defenders with the most clean sheets, counted from our own line-ups")
        List<PlayerLeader> topCleanSheetsDefenders
) {

    @Schema(description = "A player row of a season leaderboard.")
    public record PlayerLeader(
            @Schema(description = "Player apiId") long apiId,
            String name,
            String photo,
            TeamInfo team,
            @Schema(description = "Goals, assists or clean sheets, depending on the board") int value
    ) {
    }
}
