package com.fiply.scoring.internal;

import com.fiply.football.FixtureStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "A match that kicked off a while ago and still has bets waiting for their points.")
public record UnsettledMatch(
        @Schema(description = "API-Football fixture id", example = "1208021") long fixtureApiId,
        @Schema(description = "Null when the match is no longer in the football catalogue") Long leagueApiId,
        String home,
        String away,
        OffsetDateTime kickoffAt,
        @Schema(description = "Status as the last sync left it; null when the match is no longer in the catalogue")
        FixtureStatus status,
        @Schema(description = "Bets on it still waiting, postponed ones aside") long openBets,
        @Schema(description = "True when the match is finished, so POST /api/admin/fixtures/{id}/settlement "
                + "settles it; any other status means the sync has not brought the result yet")
        boolean settleable
) {
}
