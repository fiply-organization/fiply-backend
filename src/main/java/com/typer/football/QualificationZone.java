package com.typer.football;

import java.util.Locale;

public enum QualificationZone {
    CHAMPIONS_LEAGUE,
    EUROPA_LEAGUE,
    CONFERENCE_LEAGUE,
    PROMOTION,
    RELEGATION,
    KNOCKOUT_DIRECT,
    KNOCKOUT_PLAYOFF,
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

    public static QualificationZone fromLeaguePhaseDescription(String description) {
        if (description == null || description.isBlank()) {
            return ELIMINATED;
        }
        String normalized = description.toLowerCase(Locale.ROOT);
        if (normalized.contains("knockout")) {
            return KNOCKOUT_DIRECT;
        }
        if (normalized.contains("play-off") || normalized.contains("play off") || normalized.contains("playoff")) {
            return KNOCKOUT_PLAYOFF;
        }
        return ELIMINATED;
    }
}
