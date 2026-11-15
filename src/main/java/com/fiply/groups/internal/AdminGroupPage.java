package com.fiply.groups.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Schema(description = "One page of groups, newest first.")
public record AdminGroupPage(
        @Schema(description = "How many groups match, across every page") long total,
        List<Row> groups
) {

    @Schema(name = "AdminGroupRow", description = "A group in the back-office list.")
    public record Row(
            UUID id,
            String name,
            long memberCount,
            @Schema(description = "Null only for a group that lost its owner, which should not happen")
            @Nullable UUID ownerId,
            @Nullable String ownerLogin,
            @Schema(description = "apiIds of the competitions whose season the group plays now")
            List<Long> leagueApiIds,
            OffsetDateTime createdAt
    ) {
    }
}
