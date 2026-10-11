package com.fiply.football.internal.web;

import com.fiply.shared.game.SeasonMarketType;

public class NotAPlayerMarketException extends RuntimeException {

    public NotAPlayerMarketException(SeasonMarketType market) {
        super(market + " is a team market, so it has no player candidates; use the team picker");
    }
}
