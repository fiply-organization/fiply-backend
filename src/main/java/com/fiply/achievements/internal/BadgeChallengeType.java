package com.fiply.achievements.internal;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "What a monthly challenge counts. MATCHES_WITH_POINTS: matches kicking off in the month in "
        + "which the player's match bets brought at least one point together. SCORERS_HIT: scorers hit in matches kicking "
        + "off in the month; only a hit player counts, never a correct 'no scorer' pick. More kinds come with later "
        + "months.")
public enum BadgeChallengeType {

    MATCHES_WITH_POINTS,
    SCORERS_HIT
}
