package com.typer.football.internal.client.exception;

public class ApiFootballRateLimitException extends ApiFootballBackoffException {

    public ApiFootballRateLimitException(String message) {
        super(message);
    }
}
