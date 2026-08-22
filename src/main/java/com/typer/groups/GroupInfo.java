package com.typer.groups;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "A group the user belongs to, with the competitions it tracks.")
public record GroupInfo(
        UUID id,
        String name,
        @Schema(description = "apiIds of competitions tracked by this group; drives the "
                + "\"competitions assigned to groups\" section of the catalog") List<Long> leagueApiIds,
        @Schema(description = "True when the signed-in player owns this group. An owner cannot simply walk "
                + "away: they hand the group over or dissolve it, and the same holds before deleting the "
                + "account") boolean owner
) {
}
