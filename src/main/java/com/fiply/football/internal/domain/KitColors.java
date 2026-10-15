package com.fiply.football.internal.domain;

import java.util.Locale;
import java.util.regex.Pattern;

public record KitColors(String shirt, String number, String border) {

    private static final Pattern PROVIDER_HEX = Pattern.compile("#?[0-9a-fA-F]{6}");

    public static KitColors fromProvider(String shirt, String number, String border) {
        if (!isHex(shirt) || !isHex(number) || !isHex(border)) {
            return null;
        }
        return new KitColors(normalize(shirt), normalize(number), normalize(border));
    }

    private static boolean isHex(String value) {
        return value != null && PROVIDER_HEX.matcher(value.trim()).matches();
    }

    private static String normalize(String value) {
        String hex = value.trim();
        return "#" + (hex.startsWith("#") ? hex.substring(1) : hex).toUpperCase(Locale.ROOT);
    }
}
