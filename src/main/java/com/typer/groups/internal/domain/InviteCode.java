package com.typer.groups.internal.domain;

import java.security.SecureRandom;
import java.util.Locale;

public final class InviteCode {

    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int HALF = 4;
    private static final SecureRandom RANDOM = new SecureRandom();

    private InviteCode() {
    }

    public static String generate() {
        return block() + "-" + block();
    }

    public static String normalize(String code) {
        if (code == null) {
            return null;
        }
        StringBuilder cleaned = new StringBuilder(HALF * 2);
        for (char character : code.toUpperCase(Locale.ROOT).toCharArray()) {
            if (ALPHABET.indexOf(character) >= 0) {
                cleaned.append(character);
            }
        }
        if (cleaned.length() != HALF * 2) {
            return cleaned.toString();
        }
        return cleaned.substring(0, HALF) + "-" + cleaned.substring(HALF);
    }

    private static String block() {
        StringBuilder block = new StringBuilder(HALF);
        for (int i = 0; i < HALF; i++) {
            block.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return block.toString();
    }
}
