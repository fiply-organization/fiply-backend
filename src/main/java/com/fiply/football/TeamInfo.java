package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A team: apiId, name, short code and crest.")
public record TeamInfo(
        long apiId,
        String name,
        @Schema(description = "Short code shown on match cards", example = "FCB") String code,
        String logo,
        @Schema(description = "True for a national team, false for a club; null until the team list of a "
                + "competition it plays in has been synced")
        Boolean national
) {
}
