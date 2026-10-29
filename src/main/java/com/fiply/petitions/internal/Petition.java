package com.fiply.petitions.internal;

import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public enum Petition {

    LEWANDOWSKI_2020("lewandowski-2020", "2026-10-29", Map.of(
            SignatureLanguage.PL, "/lewandowski-zlota-pilka-2020",
            SignatureLanguage.EN, "/en/lewandowski-ballon-dor-2020"));

    private final String slug;
    private final String consentVersion;
    private final Map<SignatureLanguage, String> pages;

    Petition(String slug, String consentVersion, Map<SignatureLanguage, String> pages) {
        this.slug = slug;
        this.consentVersion = consentVersion;
        this.pages = pages;
    }

    public String slug() {
        return slug;
    }

    public String consentVersion() {
        return consentVersion;
    }

    public String page(SignatureLanguage language) {
        return pages.get(language);
    }

    public static Optional<Petition> bySlug(String slug) {
        return Stream.of(values()).filter(petition -> petition.slug.equals(slug)).findFirst();
    }
}
