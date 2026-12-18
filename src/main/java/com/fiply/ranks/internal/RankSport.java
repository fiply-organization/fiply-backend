package com.fiply.ranks.internal;

import java.util.Locale;

public final class RankSport {

    public static final String FOOTBALL = "football";
    static final String STORED_FOOTBALL = "FOOTBALL";

    private RankSport() {
    }

    public static String require(String sport) {
        if (sport == null || !FOOTBALL.equals(sport.trim().toLowerCase(Locale.ROOT))) {
            throw new UnknownRankSportException(sport);
        }
        return STORED_FOOTBALL;
    }

    static String idOf(String stored) {
        return stored.toLowerCase(Locale.ROOT);
    }
}
