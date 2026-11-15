package com.fiply.predictions.internal;

import com.fiply.users.Avatar;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

@Schema(description = "Two players' lifetime numbers side by side. Only somebody you share a group with "
        + "can be compared, which is the same rule that governs seeing their bets on a match.")
public record PlayerComparison(
        @Schema(description = "The player asking") Side me,
        @Schema(description = "The player being compared against") Side them
) {

    @Schema(name = "PlayerComparisonSide", description = "One player's side of the comparison.")
    public record Side(
            UUID userId,
            @Schema(description = "Public nickname") @Nullable String login,
            @Schema(description = "Avatar, null when the player has none") @Nullable Avatar avatar,
            @Schema(description = "Settled bets, counted the way the profile counts them") long predictions,
            @Schema(description = "Points earned divided by the most the settled bets could have earned, 0..1, "
                    + "counted the way the profile counts it; null until something is settled")
            @Nullable Double accuracy,
            @Schema(description = "Points from every settled bet") long points
    ) {
    }
}
