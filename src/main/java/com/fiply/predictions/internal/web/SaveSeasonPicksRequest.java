package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.SaveSeasonPicksCommand;
import com.fiply.shared.game.SeasonMarketType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

@Schema(description = "Every season pick of one competition in one request, mirroring the single "
        + "\"save picks\" button. A market left out of the list keeps its pick; an empty list is rejected "
        + "so a lost request body cannot wipe the lot.")
record SaveSeasonPicksRequest(
        @NotEmpty(message = "at least one pick is required")
        List<@NotNull(message = "a pick must not be null") @Valid Pick> picks
) {

    @Schema(name = "SeasonPickInput",
            description = "One pick. Fill teamApiId for TEAM markets and playerApiId for PLAYER ones.")
    record Pick(
            @NotNull(message = "market type is required") SeasonMarketType type,
            @Positive(message = "teamApiId must be positive") Long teamApiId,
            @Positive(message = "playerApiId must be positive") Long playerApiId
    ) {
    }

    SaveSeasonPicksCommand toCommand() {
        return new SaveSeasonPicksCommand(picks.stream()
                .map(pick -> new SaveSeasonPicksCommand.Pick(pick.type(), pick.teamApiId(), pick.playerApiId()))
                .toList());
    }
}
