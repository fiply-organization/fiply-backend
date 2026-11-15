package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

@Schema(description = "A squad player, ranked as a scorer/assist quick-pick candidate.")
public record PlayerCandidate(
        @Schema(description = "Player apiId") long apiId,
        @Nullable String name,
        @Schema(description = "Position, e.g. Attacker/Midfielder/Defender/Goalkeeper") @Nullable String position,
        @Nullable Integer shirtNumber,
        @Schema(description = "Always null for now: Fiply shows no photos of real people, for licensing reasons") @Nullable String photo,
        @Schema(description = "apiId of the player's team") long teamApiId,
        @Schema(description = "Goals scored this season; null when the provider reported nothing for "
                + "this player, which is not the same as zero") @Nullable Integer seasonGoals,
        @Schema(description = "Assists this season; null when the provider reported nothing for this "
                + "player") @Nullable Integer seasonAssists,
        @Schema(description = "Clean sheets this season, counted from our own line-ups, so 0 is a measured zero "
                + "and never stands for unknown") int seasonCleanSheets,
        @Schema(description = "Season the numbers above belong to, for the picker subtitle",
                example = "26/27") String seasonLabel,
        @Schema(description = "The previous season or edition of this competition, \"25/26\" for a club "
                + "season and \"2022\" for a national-team tournament. Null when we hold no previous season, "
                + "and then previousSeason is null too and means nothing", example = "25/26")
        @Nullable String previousSeasonLabel,
        @Schema(description = "This player's numbers in the previous season or edition of this competition, the "
                + "season-market picker's line. Null while previousSeasonLabel is set means the player did not "
                + "play in it (\"Nowy w lidze\", \"Nie występował w 2022\"). Always null on a match's squad")
        @Nullable PastFigures previousSeason,
        @Schema(description = "Kit of the player's team, the same shape as TeamLineup.kit. On a match's squad it "
                + "is the kit of this match, home or away, so it matches the line-ups; in a competition's "
                + "picker it is the team's default home kit. Null when we know no colours for the team")
        FixtureLineups.@Nullable Kit kit
) {

    @Schema(name = "PlayerPastFigures", description = "A player's numbers in the previous season or edition.")
    public record PastFigures(
            @Schema(description = "Goals, null when the provider reported none") @Nullable Integer goals,
            @Schema(description = "Assists, null when the provider reported none") @Nullable Integer assists,
            @Schema(description = "Clean sheets, null when we did not collect that season's line-ups, so it "
                    + "is unknown rather than zero") @Nullable Integer cleanSheets
    ) {
    }
}
