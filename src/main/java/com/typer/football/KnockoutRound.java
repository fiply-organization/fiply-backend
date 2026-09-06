package com.typer.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Locale;
import java.util.Optional;

@Schema(description = "A knockout round, named so a client can label it in its own language. The provider "
        + "writes rounds as free English text, so OTHER carries everything we cannot name - the early "
        + "rounds of a domestic cup, which have no fixed place in the ladder. Read the round's label for "
        + "those and its order for the sequence.")
public enum KnockoutRound {

    PLAY_OFF,
    ROUND_OF_128,
    ROUND_OF_64,
    ROUND_OF_32,
    ROUND_OF_16,
    QUARTER_FINALS,
    SEMI_FINALS,
    THIRD_PLACE,
    FINAL,
    OTHER;

    public static Optional<KnockoutRound> of(String round) {
        if (round == null || round.isBlank()) {
            return Optional.empty();
        }
        String normalized = round.toLowerCase(Locale.ROOT);
        if (playedInATable(normalized)) {
            return Optional.empty();
        }
        return Optional.of(name(normalized));
    }

    private static boolean playedInATable(String normalized) {
        return normalized.contains("group")
                || normalized.contains("league stage")
                || normalized.contains("regular season")
                || normalized.contains("matchday");
    }

    private static KnockoutRound name(String normalized) {
        if (normalized.contains("3rd place") || normalized.contains("third place")) {
            return THIRD_PLACE;
        }
        if (normalized.contains("quarter")) {
            return QUARTER_FINALS;
        }
        if (normalized.contains("semi")) {
            return SEMI_FINALS;
        }
        if (normalized.contains("play-off") || normalized.contains("play off") || normalized.contains("playoff")) {
            return PLAY_OFF;
        }
        if (normalized.contains("round of 128")) {
            return ROUND_OF_128;
        }
        if (normalized.contains("round of 64")) {
            return ROUND_OF_64;
        }
        if (normalized.contains("round of 32")) {
            return ROUND_OF_32;
        }
        if (normalized.contains("round of 16")) {
            return ROUND_OF_16;
        }
        if (isTheFinalItself(normalized)) {
            return FINAL;
        }
        return OTHER;
    }

    private static boolean isTheFinalItself(String normalized) {
        for (String word : normalized.split("[^a-z]+")) {
            if ("final".equals(word)) {
                return true;
            }
        }
        return false;
    }
}
