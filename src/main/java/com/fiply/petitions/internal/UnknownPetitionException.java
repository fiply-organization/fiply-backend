package com.fiply.petitions.internal;

public class UnknownPetitionException extends RuntimeException {

    public UnknownPetitionException() {
        super("No such petition");
    }
}
