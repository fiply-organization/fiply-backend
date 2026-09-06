package com.typer.predictions.internal;

import com.typer.shared.game.SeasonMarketType;

import java.time.OffsetDateTime;

public class SeasonMarketClosedException extends RuntimeException {

    public SeasonMarketClosedException(SeasonMarketType type, OffsetDateTime deadline) {
        super("Market " + type + " closed at " + deadline);
    }
}
