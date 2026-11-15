package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Line-ups of a match. Providers publish them about an hour before kickoff, "
        + "so before availableFrom this comes back empty instead of 404.")
public record FixtureLineups(
        @Schema(description = "Fixture apiId") long fixtureApiId,
        @Schema(description = "Moment line-ups are expected, one hour before kickoff") OffsetDateTime availableFrom,
        @Schema(description = "False while we have nothing yet: too early, or the provider has not published them")
        boolean available,
        TeamLineup home,
        TeamLineup away
) {

    @Schema(description = "One team's line-up.")
    public record TeamLineup(
            TeamInfo team,
            @Schema(example = "4-3-3") @Nullable String formation,
            @Schema(description = "Colours the team wore in this match, so the away side usually shows its away "
                    + "kit. Where the provider sent none, or not all of them, the team's default kit for this side "
                    + "(home or away) fills the gaps, also before the line-ups are out; null only when we know "
                    + "neither. A team without the provider's colours may wear its other default kit instead, "
                    + "when that is what keeps the two teams' outfield shirts apart on the match's graphics: "
                    + "the away team changes first, then the home team; the provider's colours never change")
            @Nullable Kit kit,
            @Nullable Coach coach,
            List<LineupPlayer> startingXi,
            List<LineupPlayer> substitutes
    ) {
    }

    @Schema(description = "Kit colours: outfield players and the goalkeeper wear different shirts, so a client "
            + "picks the set by the player's position G. A set is null when no source has it.")
    public record Kit(@Nullable KitColors outfield, @Nullable KitColors goalkeeper) {
    }

    @Schema(description = "One kit as #RRGGBB colours. Shirt and border are null on their own when no source "
            + "has them, and the others still apply.")
    public record KitColors(
            @Schema(example = "#DA291C") @Nullable String shirt,
            @Schema(description = "Colour of the shirt number. When no source has it, #0D0D0F or #FAFAFA, whichever "
                    + "contrasts more with the shirt; null only when the shirt colour is unknown too",
                    example = "#FFFFFF") @Nullable String number,
            @Schema(example = "#DA291C") @Nullable String border
    ) {
    }

    @Schema(description = "Team coach.")
    public record Coach(@Nullable Long apiId, @Nullable String name, @Schema(description = "Always null for now: Fiply shows no photos of real people, for licensing reasons, and draws the shirt instead. The field stays so it can come back without a contract change") @Nullable String photo) {
    }

    @Schema(description = "A player slot in the line-up, with his season numbers for the roster row.")
    public record LineupPlayer(
            @Schema(description = "Player apiId; null when the provider has not identified the player yet, "
                    + "usually a youth player or a fresh signing. Such a player still takes his place in the line-up, "
                    + "but has no season numbers and nothing to link to") @Nullable Long apiId,
            @Nullable String name,
            @Schema(description = "Player photo. Always null for now: Fiply shows no photos of real people, for licensing reasons, and draws the shirt instead. The field stays so it can come back without a contract change") @Nullable String photo,
            @Nullable Integer shirtNumber,
            @Schema(description = "Line-up position code: G/D/M/F", example = "F") @Nullable String position,
            @Schema(description = "Pitch coordinates as row:column", example = "3:2") @Nullable String grid,
            @Schema(description = "Goals this season; null when the provider reported nothing for this player, "
                    + "which is not the same as zero") @Nullable Integer seasonGoals,
            @Schema(description = "Assists this season; null when the provider reported nothing for this player")
            @Nullable Integer seasonAssists,
            @Schema(description = "Clean sheets this season, counted from our own line-ups, so 0 is a measured "
                    + "zero. Null only when we know nothing of the player this season. Shown on goalkeeper and "
                    + "defender rows")
            @Nullable Integer seasonCleanSheets
    ) {
    }
}
