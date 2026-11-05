package com.fiply.football;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

@Schema(description = "A knockout round, named so a client can label it in its own language. The provider "
        + "writes rounds as free English text, so OTHER carries everything we cannot name - the early "
        + "rounds of a domestic cup, which have no fixed place in the ladder. Read the round's label for "
        + "those and its order for the sequence. In a competition with a league phase PLAY_OFF is the "
        + "round between the league phase and the round of 16, which the provider names \"Round of 32\".")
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

    private static final Pattern NATIONS_LEAGUE_TIER_ROUND = Pattern.compile("league [a-d] - \\d+|play-offs [a-d]/[a-d]");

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

    public static Optional<KnockoutRound> of(String round, boolean afterLeaguePhase) {
        return of(round).map(code -> afterLeaguePhase && code == ROUND_OF_32 ? PLAY_OFF : code);
    }

    public static boolean namesLeaguePhase(String round) {
        if (round == null) {
            return false;
        }
        String normalized = round.toLowerCase(Locale.ROOT);
        return normalized.contains("league stage") || normalized.contains("league phase");
    }

    public static boolean namesGroupStage(String round) {
        if (round == null) {
            return false;
        }
        String normalized = round.toLowerCase(Locale.ROOT).trim();
        return normalized.contains("group") || NATIONS_LEAGUE_TIER_ROUND.matcher(normalized).matches();
    }

    private static boolean playedInATable(String normalized) {
        return namesGroupStage(normalized)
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
