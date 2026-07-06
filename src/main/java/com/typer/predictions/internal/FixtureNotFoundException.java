package com.typer.predictions.internal;

public class FixtureNotFoundException extends RuntimeException {

    public FixtureNotFoundException(long fixtureApiId) {
        super("Fixture " + fixtureApiId + " not found");
    }
}
