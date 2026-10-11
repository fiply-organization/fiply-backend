package com.fiply.users.internal.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class LanguageTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "pl|PL",
            "pl-PL|PL",
            "pl-PL,pl;q=0.9,en;q=0.8|PL",
            "en-US,en;q=0.9|EN",
            "de-DE,pl;q=0.5|PL",
            "en;q=0.4,pl;q=0.9|PL"
    })
    void theFirstLanguageWeSpeakInThePhonesOrderWins(String header, Language expected) {
        assertThat(Language.preferredIn(header)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"de-DE", "not a header;;q=x"})
    void anythingElseFallsBackToEnglish(String header) {
        assertThat(Language.preferredIn(header)).isEqualTo(Language.EN);
    }
}
