package com.typer.predictions.internal;

public class PredictionsNotVisibleException extends RuntimeException {

    public PredictionsNotVisibleException(long fixtureApiId) {
        super("Predictions of fixture " + fixtureApiId + " stay private until it kicks off");
    }
}
