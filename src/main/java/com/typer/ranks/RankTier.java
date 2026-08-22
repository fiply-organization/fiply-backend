package com.typer.ranks;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Rank ladder: unranked until the player has enough settled bets, then five "
        + "divisions in each metal, then master at the top.")
public enum RankTier {

    UNRANKED,
    BRONZE_1, BRONZE_2, BRONZE_3, BRONZE_4, BRONZE_5,
    SILVER_1, SILVER_2, SILVER_3, SILVER_4, SILVER_5,
    GOLD_1, GOLD_2, GOLD_3, GOLD_4, GOLD_5,
    PLATINUM_1, PLATINUM_2, PLATINUM_3, PLATINUM_4, PLATINUM_5,
    DIAMOND_1, DIAMOND_2, DIAMOND_3, DIAMOND_4, DIAMOND_5,
    MASTER;

    public static final RankTier LOWEST_RANKED = BRONZE_1;

    public boolean isRanked() {
        return this != UNRANKED;
    }
}
