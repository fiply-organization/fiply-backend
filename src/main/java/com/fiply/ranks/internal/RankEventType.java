package com.fiply.ranks.internal;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.EnumSet;
import java.util.Set;

@Schema(description = "FIRST_RANK: the rank revealed after the first 15 settled bets of a season; PROMOTED and DEMOTED: "
        + "a move to another metal, never a step within one; ACT_ENDED: act 1 is over and the break before act 2 "
        + "has begun; SEASON_ENDED: act 2 and with it the season is over, the next one starts from scratch.")
public enum RankEventType {

    FIRST_RANK,
    PROMOTED,
    DEMOTED,
    ACT_ENDED,
    SEASON_ENDED;

    public static final Set<RankEventType> MILESTONES = EnumSet.of(FIRST_RANK, PROMOTED, DEMOTED);
}
