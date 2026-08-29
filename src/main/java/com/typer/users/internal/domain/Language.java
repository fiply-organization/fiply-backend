package com.typer.users.internal.domain;

import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

public enum Language {

    EN(Locale.ENGLISH),
    PL(Locale.of("pl"));

    private final Locale locale;

    Language(Locale locale) {
        this.locale = locale;
    }

    public Locale locale() {
        return locale;
    }

    public static Optional<Language> parse(String tag) {
        return tag == null
                ? Optional.empty()
                : Stream.of(values()).filter(language -> language.name().equalsIgnoreCase(tag)).findFirst();
    }
}
