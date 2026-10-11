package com.fiply.predictions.internal;

public class PredictionLockedException extends RuntimeException {

    public PredictionLockedException(long fixtureApiId) {
        super("Fixture " + fixtureApiId + " is locked for predictions");
    }
}
