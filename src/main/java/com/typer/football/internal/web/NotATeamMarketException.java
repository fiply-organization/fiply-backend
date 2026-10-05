package com.typer.football.internal.web;

import com.typer.shared.game.SeasonMarketType;

public class NotATeamMarketException extends RuntimeException {

    public NotATeamMarketException(SeasonMarketType market) {
        super(market + " is a player market, so it has no team candidates; use the player picker");
    }
}
