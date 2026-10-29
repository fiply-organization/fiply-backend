package com.fiply.petitions.internal;

import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

public enum SignatureLanguage {

    PL(Locale.of("pl")),
    EN(Locale.ENGLISH);

    private final Locale locale;

    SignatureLanguage(Locale locale) {
        this.locale = locale;
    }

    public Locale locale() {
        return locale;
    }

    public static Optional<SignatureLanguage> parse(String tag) {
        return Stream.of(values()).filter(language -> language.name().equalsIgnoreCase(tag)).findFirst();
    }
}
