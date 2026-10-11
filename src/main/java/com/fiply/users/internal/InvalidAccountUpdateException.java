package com.fiply.users.internal;

public class InvalidAccountUpdateException extends RuntimeException {

    public InvalidAccountUpdateException(String message) {
        super(message);
    }
}
