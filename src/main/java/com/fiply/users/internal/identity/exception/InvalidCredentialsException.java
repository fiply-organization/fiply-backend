package com.fiply.users.internal.identity.exception;

public class InvalidCredentialsException extends RuntimeException {

    private final transient Integer attemptsLeft;
    private final transient Boolean codeExpired;

    public InvalidCredentialsException(String message) {
        this(message, null, null);
    }

    public InvalidCredentialsException(String message, Integer attemptsLeft, Boolean codeExpired) {
        super(message);
        this.attemptsLeft = attemptsLeft;
        this.codeExpired = codeExpired;
    }

    public Integer attemptsLeft() {
        return attemptsLeft;
    }

    public Boolean codeExpired() {
        return codeExpired;
    }
}
