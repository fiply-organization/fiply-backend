package com.fiply.petitions.internal;

public class UnknownSignatureLinkException extends RuntimeException {

    public UnknownSignatureLinkException() {
        super("Invalid or expired link");
    }
}
