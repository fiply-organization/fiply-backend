package com.fiply.football.internal.web;

import com.fiply.football.CompetitionInfo;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "A sport of GET /api/sports together with its competitions, as GET /api/sports/{id}/competitions "
        + "lists them.")
record SportCatalogueView(
        @Schema(description = "Sport id used in paths", example = "football") String id,
        String name,
        @Schema(description = "Section: sport or esport") String category,
        @Schema(description = "Whether predictions are available for this sport") boolean available,
        @Schema(description = "Display order") int order,
        @Schema(description = "Leagues and cups of the sport, ordered by country and name; empty for a sport "
                + "without any") List<CompetitionInfo> competitions
) {
}
