package com.typer.predictions.internal;

import com.typer.shared.game.SeasonMarketType;

public class SeasonMarketClosedException extends RuntimeException {

    public SeasonMarketClosedException(SeasonMarketType type) {
        super("Market " + type + " closed when the season kicked off");
    }
}
