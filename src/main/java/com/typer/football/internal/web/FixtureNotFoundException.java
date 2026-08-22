package com.typer.football.internal.web;

public class FixtureNotFoundException extends RuntimeException {

    public FixtureNotFoundException(long fixtureApiId) {
        super("Fixture " + fixtureApiId + " not found");
    }
}
