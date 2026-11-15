package com.fiply.football.internal.domain;

import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

public record KitColors(@Nullable String shirt, @Nullable String number, @Nullable String border) {

    private static final Pattern PROVIDER_HEX = Pattern.compile("#?[0-9a-fA-F]{6}");
    private static final String DARK_NUMBER = "#0D0D0F";
    private static final String LIGHT_NUMBER = "#FAFAFA";

    public static KitColors fromProvider(String shirt, String number, String border) {
        if (!isHex(shirt) || !isHex(number) || !isHex(border)) {
            return null;
        }
        return new KitColors(normalize(shirt), normalize(number), normalize(border));
    }

    public static KitColors fromStored(String shirt, String number, String border) {
        KitColors colors = new KitColors(stored(shirt), stored(number), stored(border));
        return colors.shirt() == null && colors.number() == null && colors.border() == null ? null : colors;
    }

    public static KitColors orElse(KitColors preferred, KitColors fallback) {
        if (preferred == null) {
            return fallback;
        }
        if (fallback == null) {
            return preferred;
        }
        return new KitColors(
                preferred.shirt() != null ? preferred.shirt() : fallback.shirt(),
                preferred.number() != null ? preferred.number() : fallback.number(),
                preferred.border() != null ? preferred.border() : fallback.border());
    }

    public KitColors withReadableNumber() {
        if (number != null || shirt == null) {
            return this;
        }
        return new KitColors(shirt, contrast(shirt, DARK_NUMBER) >= contrast(shirt, LIGHT_NUMBER) ? DARK_NUMBER : LIGHT_NUMBER,
                border);
    }

    private static double contrast(String first, String second) {
        double a = luminance(first);
        double b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static double luminance(String hex) {
        return 0.2126 * channel(hex, 1) + 0.7152 * channel(hex, 3) + 0.0722 * channel(hex, 5);
    }

    private static double channel(String hex, int from) {
        double value = Integer.parseInt(hex.substring(from, from + 2), 16) / 255.0;
        return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    private static String stored(String value) {
        return isHex(value) ? normalize(value) : null;
    }

    private static boolean isHex(String value) {
        return value != null && PROVIDER_HEX.matcher(value.trim()).matches();
    }

    private static String normalize(String value) {
        String hex = value.trim();
        return "#" + (hex.startsWith("#") ? hex.substring(1) : hex).toUpperCase(Locale.ROOT);
    }
}
