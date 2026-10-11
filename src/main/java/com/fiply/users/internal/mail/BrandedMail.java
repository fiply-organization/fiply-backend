package com.fiply.users.internal.mail;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

public record BrandedMail(
        String to,
        Locale locale,
        String subject,
        String heading,
        String intro,
        String code,
        Action action,
        List<String> notes
) {

    public record Action(String label, String url) {
    }

    public static BrandedMail withCode(String to, Locale locale, String subject, String heading, String intro,
                                       String code, List<String> notes) {
        return new BrandedMail(to, locale, subject, heading, intro, code, null, List.copyOf(notes));
    }

    public static BrandedMail withAction(String to, Locale locale, String subject, String heading, String intro,
                                         Action action, List<String> notes) {
        return new BrandedMail(to, locale, subject, heading, intro, null, action, List.copyOf(notes));
    }

    public String text() {
        String highlight = code != null ? code : action.url();
        return Stream.concat(Stream.of(heading, intro, highlight), notes.stream())
                .reduce((left, right) -> left + System.lineSeparator() + System.lineSeparator() + right)
                .orElse("");
    }
}
