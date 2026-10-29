package com.fiply.moderation.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "One player's report on another for one reason. A reporter who picks several reasons "
        + "appears once per reason; the same reason again only refreshes the time.")
public record ReportView(
        UUID reporterId,
        @Schema(description = "Reporter's nickname, null once their account is gone") String reporterLogin,
        UUID reportedId,
        @Schema(description = "Reported player's nickname, null once their account is gone") String reportedLogin,
        @Schema(description = "How many different players have reported this player, for any reason, this report included", example = "3")
        long reportsAgainstPlayer,
        ReportReason reason,
        OffsetDateTime reportedAt
) {
}
