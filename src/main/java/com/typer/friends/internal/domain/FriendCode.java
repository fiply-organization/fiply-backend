package com.typer.friends.internal.domain;

import java.security.SecureRandom;
import java.util.Locale;

public final class FriendCode {

    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private FriendCode() {
    }

    public static String generate() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    public static String normalize(String code) {
        if (code == null) {
            return "";
        }
        StringBuilder cleaned = new StringBuilder(LENGTH);
        for (char character : code.toUpperCase(Locale.ROOT).toCharArray()) {
            if (ALPHABET.indexOf(character) >= 0) {
                cleaned.append(character);
            }
        }
        return cleaned.toString();
    }
}
