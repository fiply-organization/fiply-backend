package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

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
            @Schema(example = "4-3-3") String formation,
            @Schema(description = "Colours the team wore in this match, so the away side usually shows its away "
                    + "kit; null when the provider sent none") Kit kit,
            Coach coach,
            List<LineupPlayer> startingXi,
            List<LineupPlayer> substitutes
    ) {
    }

    @Schema(description = "Kit colours of one match: outfield players and the goalkeeper wear different shirts, "
            + "so a client picks the set by the player's position G. Either set is null when the provider sent "
            + "none or sent it incomplete.")
    public record Kit(KitColors outfield, KitColors goalkeeper) {
    }

    @Schema(description = "One kit as #RRGGBB colours, always complete.")
    public record KitColors(
            @Schema(example = "#DA291C") String shirt,
            @Schema(description = "Colour of the shirt number", example = "#FFFFFF") String number,
            @Schema(example = "#DA291C") String border
    ) {
    }

    @Schema(description = "Team coach.")
    public record Coach(Long apiId, String name, @Schema(description = "Always null for now: Fiply shows no photos of real people, for licensing reasons, and draws the shirt instead. The field stays so it can come back without a contract change") String photo) {
    }

    @Schema(description = "A player slot in the line-up, with his season numbers for the roster row.")
    public record LineupPlayer(
            @Schema(description = "Player apiId") long apiId,
            String name,
            @Schema(description = "Player photo. Always null for now: Fiply shows no photos of real people, for licensing reasons, and draws the shirt instead. The field stays so it can come back without a contract change") String photo,
            Integer shirtNumber,
            @Schema(description = "Line-up position code: G/D/M/F", example = "F") String position,
            @Schema(description = "Pitch coordinates as row:column", example = "3:2") String grid,
            @Schema(description = "Goals this season; null when the provider reported nothing for this player, "
                    + "which is not the same as zero") Integer seasonGoals,
            @Schema(description = "Assists this season; null when the provider reported nothing for this player")
            Integer seasonAssists,
            @Schema(description = "Clean sheets this season, counted from our own line-ups, so 0 is a measured "
                    + "zero. Null only when we know nothing of the player this season. Shown on goalkeeper and "
                    + "defender rows")
            Integer seasonCleanSheets
    ) {
    }
}
