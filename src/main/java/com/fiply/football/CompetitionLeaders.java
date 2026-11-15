package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "Season leaderboards of a competition, five rows each. A player who changed clubs "
        + "inside the competition appears once, with his tallies summed across both.")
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
            @Schema(description = "Always null for now: Fiply shows no photos of real people, for licensing reasons") @Nullable String photo,
            @Schema(description = "Club the player is shown under: the one he plays for now, among the clubs he "
                    + "has figures for in this competition; the one he did more of it at when no squad says")
            TeamInfo team,
            @Schema(description = "Goals, assists or clean sheets, depending on the board") int value,
            @Schema(description = "Default home kit of that club, the same shape as TeamLineup.kit; null when we "
                    + "know no colours for it") FixtureLineups.@Nullable Kit kit,
            @Schema(description = "Shirt number at that club, as PlayerCandidate.shirtNumber; null when unknown")
            @Nullable Integer shirtNumber
    ) {
    }
}
