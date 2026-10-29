package com.fiply.groups.internal.domain;

import java.security.SecureRandom;
import java.util.Locale;

public final class InviteCode {

    private static final String ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int LENGTH = 8;
    private static final int SHARE_TOKEN_LENGTH = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private InviteCode() {
    }

    public static String generate() {
        return random(LENGTH);
    }

    public static String shareToken() {
        return random(SHARE_TOKEN_LENGTH);
    }

    private static String random(int length) {
        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    public static String normalize(String code) {
        if (code == null) {
            return null;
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
