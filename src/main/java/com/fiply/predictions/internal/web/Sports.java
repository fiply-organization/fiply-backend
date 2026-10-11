package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.UnknownSportException;

final class Sports {

    static final String FOOTBALL = "football";

    private Sports() {
    }

    static void requireKnown(String sport) {
        if (!FOOTBALL.equals(sport)) {
            throw new UnknownSportException("Unknown sport: " + sport);
        }
    }
}
