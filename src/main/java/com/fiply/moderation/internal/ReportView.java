package com.fiply.moderation.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "One player's report on another. A second report on the same player by the same reporter "
        + "replaces the first, so each pair appears once, with the latest reason and time.")
public record ReportView(
        UUID reporterId,
        @Schema(description = "Reporter's nickname, null once their account is gone") String reporterLogin,
        UUID reportedId,
        @Schema(description = "Reported player's nickname, null once their account is gone") String reportedLogin,
        @Schema(description = "How many players have reported this player, this report included", example = "3")
        long reportsAgainstPlayer,
        ReportReason reason,
        OffsetDateTime reportedAt
) {
}
