package com.typer.predictions.internal;

import com.typer.shared.game.SeasonMarketType;

public class SeasonMarketNotOpenException extends RuntimeException {

    public SeasonMarketNotOpenException(SeasonMarketType type) {
        super("Market " + type + " opens once the knockout play-offs are over");
    }
}
