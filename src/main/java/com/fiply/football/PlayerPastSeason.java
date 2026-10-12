package com.fiply.football;

import java.util.Map;

public record PlayerPastSeason(String label, Map<Long, PlayerCandidate.PastFigures> figures) {

    public static PlayerPastSeason none() {
        return new PlayerPastSeason(null, Map.of());
    }
}
