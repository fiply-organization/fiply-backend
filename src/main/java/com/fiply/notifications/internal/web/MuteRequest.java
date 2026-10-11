package com.fiply.notifications.internal.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;

@Schema(description = "How long to silence push. Leave the field out for an indefinite mute; the server turns "
        + "the duration into a deadline itself, so a client with a skewed clock cannot mute itself forever.")
record MuteRequest(
        @Schema(description = "Minutes of silence, e.g. 15, 45, 90, 720, 1440. Null means indefinitely.",
                example = "15")
        @Positive(message = "minutes must be positive")
        @Max(value = 43200, message = "minutes must not exceed 43200")
        Integer minutes
) {
}
