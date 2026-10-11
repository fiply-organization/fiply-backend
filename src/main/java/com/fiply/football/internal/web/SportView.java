package com.fiply.football.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A selectable sport in the catalog.")
record SportView(
        @Schema(description = "Sport id used in paths", example = "football") String id,
        String name,
        @Schema(description = "Section: sport or esport") String category,
        @Schema(description = "Whether predictions are available for this sport") boolean available,
        @Schema(description = "Display order") int order
) {
}
