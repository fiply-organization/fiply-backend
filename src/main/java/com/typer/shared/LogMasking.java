package com.typer.shared;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.regex.Pattern;

public final class LogMasking {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@([A-Za-z0-9.-]+)");
    private static final Pattern JWT =
            Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}");
    private static final Pattern BEARER = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern OPAQUE_SECRET =
            Pattern.compile("(?=[A-Za-z0-9_]*[0-9])(?=[A-Za-z0-9_]*[A-Za-z])[A-Za-z0-9_]{32,}");

    private LogMasking() {
    }

    public static String apply(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String masked = JWT.matcher(text).replaceAll("<jwt>");
        masked = BEARER.matcher(masked).replaceAll("Bearer <token>");
        masked = EMAIL.matcher(masked).replaceAll("<email>@$1");
        return OPAQUE_SECRET.matcher(masked).replaceAll("<secret>");
    }

    public static String describe(Throwable throwable) {
        StringWriter writer = new StringWriter();
        throwable.printStackTrace(new PrintWriter(writer));
        return apply(writer.toString());
    }
}
