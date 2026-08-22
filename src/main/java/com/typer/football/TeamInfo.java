package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A team: apiId, name, short code and crest.")
public record TeamInfo(
        long apiId,
        String name,
        @Schema(description = "Short code shown on match cards", example = "FCB") String code,
        String logo
) {
}
