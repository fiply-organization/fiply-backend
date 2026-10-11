package com.fiply.football.internal.web;

public class SportNotFoundException extends RuntimeException {

    public SportNotFoundException(String sportId) {
        super("Sport " + sportId + " not found");
    }
}
