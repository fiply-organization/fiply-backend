package com.typer.football.internal.client.exception;

public class ApiFootballException extends RuntimeException {

    public ApiFootballException(String message) {
        super(message);
    }

    public ApiFootballException(String message, Throwable cause) {
        super(message, cause);
    }
}
