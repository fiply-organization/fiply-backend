package com.fiply.friends.internal;

public class UnknownLoginException extends RuntimeException {

    public UnknownLoginException() {
        super("No player goes by that nickname");
    }
}
