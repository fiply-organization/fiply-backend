package com.fiply.football.internal.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class KitColorsTest {

    @Test
    void providerHexBecomesHashPrefixedUpperCase() {
        assertThat(KitColors.fromProvider("da291c", "#ffffff", " 1A1A1A "))
                .isEqualTo(new KitColors("#DA291C", "#FFFFFF", "#1A1A1A"));
    }

    @Test
    void aSetWithAnyColourMissingOrMalformedIsDroppedWhole() {
        assertThat(KitColors.fromProvider("da291c", null, "da291c")).isNull();
        assertThat(KitColors.fromProvider("da291c", "fff", "da291c")).isNull();
        assertThat(KitColors.fromProvider("red", "ffffff", "da291c")).isNull();
    }
}
