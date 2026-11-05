package com.fiply.football;

import java.util.Locale;

public enum QualificationZone {
    CHAMPIONS_LEAGUE,
    EUROPA_LEAGUE,
    CONFERENCE_LEAGUE,
    PROMOTION,
    RELEGATION,
    KNOCKOUT_DIRECT,
    KNOCKOUT_PLAYOFF,
    BEST_THIRD,
    ELIMINATED,
    NONE;

    public static QualificationZone fromDescription(String description) {
        if (description == null || description.isBlank()) {
            return NONE;
        }
        String normalized = description.toLowerCase(Locale.ROOT);
        if (normalized.contains("champions league")) {
            return CHAMPIONS_LEAGUE;
        }
        if (normalized.contains("europa league")) {
            return EUROPA_LEAGUE;
        }
        if (normalized.contains("conference league")) {
            return CONFERENCE_LEAGUE;
        }
        if (normalized.contains("relegation")) {
            return RELEGATION;
        }
        if (normalized.contains("promotion")) {
            return PROMOTION;
        }
        return NONE;
    }

    public static QualificationZone fromGroupDescription(String description) {
        if (description == null || description.isBlank()) {
            return ELIMINATED;
        }
        String normalized = description.toLowerCase(Locale.ROOT);
        if (normalized.contains("third-placed") || normalized.contains("third placed")) {
            return BEST_THIRD;
        }
        if (normalized.contains("relegation")) {
            return RELEGATION;
        }
        if (normalized.contains("promotion") || normalized.contains("round of") || normalized.contains("play off")
                || normalized.contains("playoff") || normalized.contains("play-off") || normalized.contains("final")
                || normalized.contains("knockout") || normalized.contains("next round")) {
            return KNOCKOUT_DIRECT;
        }
        return ELIMINATED;
    }

    public static QualificationZone fromLeaguePhaseDescription(String description) {
        if (description == null || description.isBlank()) {
            return ELIMINATED;
        }
        String normalized = description.toLowerCase(Locale.ROOT);
        if (normalized.contains("knockout") || normalized.contains("1/8") || normalized.contains("round of 16")) {
            return KNOCKOUT_DIRECT;
        }
        if (normalized.contains("play-off") || normalized.contains("play off") || normalized.contains("playoff")) {
            return KNOCKOUT_PLAYOFF;
        }
        return ELIMINATED;
    }
}
