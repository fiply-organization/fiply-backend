package com.fiply.football.internal.web;

import com.fiply.football.PlayerCandidate;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Both squads of a match once, with the server's ranking for the scorer and the assist bet. "
        + "The same players and fields as GET /api/fixtures/{id}/players, in one read instead of one per market.")
record MatchCandidates(
        @Schema(description = "Every player of both squads, each once, already in scorerOrder")
        List<PlayerCandidate> players,
        @Schema(description = "Player apiIds ranked for the scorer bet, as "
                + "/players?market=SCORER: season goals plus assists, then position, then shirt number. The first "
                + "three are the card's quick picks")
        List<Long> scorerOrder,
        @Schema(description = "Player apiIds ranked for the assist bet, as "
                + "/players?market=ASSIST: season assists first, then the scorer ranking")
        List<Long> assistOrder
) {
}
