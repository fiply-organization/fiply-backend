package com.typer.users.internal.identity.exception;

public class InvalidCredentialsException extends RuntimeException {

    private final transient Integer attemptsLeft;

    public InvalidCredentialsException(String message) {
        this(message, null);
    }

    public InvalidCredentialsException(String message, Integer attemptsLeft) {
        super(message);
        this.attemptsLeft = attemptsLeft;
    }

    public Integer attemptsLeft() {
        return attemptsLeft;
    }
}
