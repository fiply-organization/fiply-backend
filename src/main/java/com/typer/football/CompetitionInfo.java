package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A league or cup.")
public record CompetitionInfo(
        @Schema(description = "Competition apiId (API-Football league id)") long apiId,
        String name,
        @Schema(description = "League or Cup") String type,
        String logo,
        String countryName,
        String countryFlag
) {
}
