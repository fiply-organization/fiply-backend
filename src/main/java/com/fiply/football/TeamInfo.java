package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "A team: apiId, name, short code and crest.")
public record TeamInfo(
        long apiId,
        String name,
        @Schema(description = "Short code shown on match cards", example = "FCB") @Nullable String code,
        @Nullable String logo,
        @Schema(description = "True for a national team, false for a club; null until the team list of a "
                + "competition it plays in has been synced")
        @Nullable Boolean national
) {
}
