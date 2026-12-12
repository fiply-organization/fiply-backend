package com.fiply.football.internal;

public class ResultNotOverridableException extends RuntimeException {

    public ResultNotOverridableException(long fixtureApiId) {
        super("Fixture " + fixtureApiId + " is not finished and settled yet, so it has no result to override");
    }
}
