package com.typer.groups.internal.domain;

import java.security.SecureRandom;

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
        return code == null ? null : code.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private static String block() {
        StringBuilder block = new StringBuilder(HALF);
        for (int i = 0; i < HALF; i++) {
            block.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return block.toString();
    }
}
