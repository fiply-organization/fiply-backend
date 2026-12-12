package com.fiply.football.internal;

public class FixtureResultNotFoundException extends RuntimeException {

    public FixtureResultNotFoundException(long fixtureApiId) {
        super("No fixture " + fixtureApiId);
    }
}
