package com.fiply.football.internal.web;

import com.fiply.shared.game.SeasonMarketType;

public class NotATeamMarketException extends RuntimeException {

    public NotATeamMarketException(SeasonMarketType market) {
        super(market + " is a player market, so it has no team candidates; use the player picker");
    }
}
