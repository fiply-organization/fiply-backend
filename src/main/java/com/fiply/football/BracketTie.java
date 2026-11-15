package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

import java.util.List;

@Schema(description = "One pairing of a knockout round: a single match in most competitions, two legs where "
        + "the competition plays them. The card score is the aggregate over the legs, computed here rather "
        + "than left to the client, because a tie is not decided by adding goals up: 1:1 and 1:1 is 2:2 and "
        + "somebody still went through on penalties.")
public record BracketTie(
        @Schema(description = "Identifies the tie inside the bracket and is what feeders point at. It is the "
                + "first leg's fixture apiId, so it is stable, but do not use it as a fixture id: read legs "
                + "for those. A tie not drawn yet has a negative id, stable until its fixtures exist, when it "
                + "takes the first leg's id like any other") long id,
        @Schema(description = "The side that played at home in the first leg. The aggregate below is written "
                + "from this side's point of view. Null, like away, in a tie not drawn yet") @Nullable TeamInfo home,
        @Nullable TeamInfo away,
        @Schema(description = "Aggregate goals over the legs played so far, oriented to home and away above. "
                + "Null until at least one leg has a score") @Nullable Integer scoreHome,
        @Nullable Integer scoreAway,
        @Schema(description = "Shoot-out score of the leg that decided the tie, null unless there was one")
        @Nullable Integer penaltyHome,
        @Nullable Integer penaltyAway,
        @Schema(description = "Who goes through, null while the tie is undecided. A single match takes it "
                + "from the provider's own winner flag, so extra time and penalties are already accounted "
                + "for; a two-legged tie takes the higher aggregate and falls back to the shoot-out. The "
                + "away-goals rule is not applied - competitions dropped it in 2021")
        @Nullable Long winnerTeamApiId,
        @Schema(description = "The matches of this tie, earliest first. Empty in a tie not drawn yet")
        List<BracketLeg> legs,
        @Schema(description = "Ties of the previous round whose winners meet here, by tie id - the edges to "
                + "draw into this card. Empty in the first round, and empty wherever the previous round is "
                + "not in the bracket yet. Where the draw fixes the path ahead (the UEFA competitions from the "
                + "round of 16) the later rounds come before their fixtures, as ties not drawn yet - no teams, "
                + "no legs - whose feeders already point at the ties they will be fed by. A domestic cup "
                + "redraws its pairings every round, so there these edges only ever describe what has already "
                + "happened, never what is going to")
        List<Long> feeders
) {
}
