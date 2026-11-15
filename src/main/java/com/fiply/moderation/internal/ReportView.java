package com.fiply.moderation.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.UUID;

@Schema(description = "One player's report on another for one reason. A reporter who picks several reasons "
        + "appears once per reason; the same reason again only refreshes the time.")
public record ReportView(
        UUID id,
        UUID reporterId,
        @Schema(description = "Reporter's nickname, null once their account is gone") @Nullable String reporterLogin,
        UUID reportedId,
        @Schema(description = "Reported player's nickname, null once their account is gone") @Nullable String reportedLogin,
        @Schema(description = "How many different players have reported this player, for any reason, this report included", example = "3")
        long reportsAgainstPlayer,
        ReportReason reason,
        OffsetDateTime reportedAt,
        @Schema(description = "When an admin closed it; null while open. Reporting again reopens it")
        @Nullable OffsetDateTime resolvedAt,
        @Schema(description = "The admin who closed it, null while open or once that account is gone")
        @Nullable UUID resolvedBy,
        @Schema(description = "The admin's note, seen only in the back office") @Nullable String resolutionNote
) {
}
