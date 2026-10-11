package com.fiply.predictions.internal;

public class PredictionResultNotReadyException extends RuntimeException {

    public PredictionResultNotReadyException(long fixtureApiId) {
        super("Prediction result for fixture " + fixtureApiId + " is not available yet");
    }
}
