package com.typer.ranks;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A metal with all five of its divisions, or one of the two tiers that has none.")
public enum RankFamily {

    UNRANKED, BRONZE, SILVER, GOLD, PLATINUM, DIAMOND, MASTER;

    public boolean contains(RankTier tier) {
        return tier.name().equals(name()) || tier.name().startsWith(name() + "_");
    }
}
