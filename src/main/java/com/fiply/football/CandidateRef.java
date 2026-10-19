package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A team or a player named for display: what to write and what to draw next to it.")
public record CandidateRef(
        @Schema(description = "Team or player apiId") long apiId,
        String name,
        @Schema(description = "Team logo, null when the provider never sent one. Always null for a player: "
                + "Fiply shows no photos of real people, for licensing reasons")
        String imageUrl,
        @Schema(description = "A player's shirt number at his club, as PlayerCandidate.shirtNumber; null when "
                + "unknown and always null for a team") Integer shirtNumber,
        @Schema(description = "Default home kit of a player's club, as PlayerCandidate.kit; null when we know no "
                + "colours for it and always null for a team") FixtureLineups.Kit kit
) {
}
