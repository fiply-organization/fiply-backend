package com.fiply.petitions.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A petition and how many confirmed signatures it has.")
record PetitionView(
        @Schema(example = "lewandowski-2020")
        String petition,

        @Schema(description = "Confirmed signatures from every language together", example = "20200")
        long signatures
) {
}
