package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Season leaderboards of a competition. Clean-sheet boards are not here: "
        + "API-Football does not expose per-player clean sheets, they need match lineups first.")
public record CompetitionLeaders(
        List<PlayerLeader> topScorers,
        List<PlayerLeader> topAssists
) {

    @Schema(description = "A player row of a season leaderboard.")
    public record PlayerLeader(
            @Schema(description = "Player apiId") long apiId,
            String name,
            String photo,
            TeamInfo team,
            @Schema(description = "Goals or assists, depending on the board") int value
    ) {
    }
}
