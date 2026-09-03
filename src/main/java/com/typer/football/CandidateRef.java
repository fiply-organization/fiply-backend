package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A team or a player named for display: what to write and what to draw next to it.")
public record CandidateRef(
        @Schema(description = "Team or player apiId") long apiId,
        String name,
        @Schema(description = "Team logo or player photo, null when the provider never sent one")
        String imageUrl
) {
}
