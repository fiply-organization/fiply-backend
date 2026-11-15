package com.fiply.football.internal;

import com.fiply.football.FixtureLineups;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class KitContrastTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(nullValues = "-", value = {
            "red against yellow-bordered grey takes the border, #E41E2C, #E41E2C, #CBCBCB, #1880FF, true",
            "grey too close to the draw segment and no border, #E41E2C, #E41E2C, #CBCBCB, -, false",
            "navy against black both lightened alike, #18345E, #18345E, #000000, #000000, false",
            "white against black, #FFFFFF, #FFFFFF, #000000, #000000, true",
            "two reds without a border, #DA291C, -, #C8102E, -, false",
            "two reds where the away border is white, #DA291C, -, #C8102E, #FFFFFF, true",
            "black against navy once both are lightened, #1A1A1A, -, #001F5B, -, true",
            "red against green, #E10000, #FFFFFF, #00842C, #00842C, true",
            "green against navy, #00842C, #00842C, #0D1B5C, #0D1B5C, true",
            "a silver home shirt is the draw segment's colour, #C0C4CC, -, #E10000, -, false"
    })
    void agreesWithTheAppsGraphicColours(String description, String homeShirt, String homeBorder,
                                         String awayShirt, String awayBorder, boolean distinct) {
        assertThat(KitContrast.distinct(kit(homeShirt, homeBorder), kit(awayShirt, awayBorder))).isEqualTo(distinct);
    }

    @ParameterizedTest(name = "home {0}, away {1}")
    @CsvSource(nullValues = "-", value = {"-, #FFFFFF", "#FFFFFF, -"})
    void aSideWithoutAShirtColourNeverPasses(String homeShirt, String awayShirt) {
        assertThat(KitContrast.distinct(kit(homeShirt, null), kit(awayShirt, null))).isFalse();
    }

    @Test
    void twoRedsTheChartCanTellApartAreNotClearlyDistinctShirts() {
        assertThat(KitContrast.distinct(kit("#C21522", "#C21522"), kit("#FE080A", "#FE080A"))).isTrue();
        assertThat(KitContrast.clearlyDistinct(kit("#C21522", "#C21522"), kit("#FE080A", "#FE080A"))).isFalse();
        assertThat(KitContrast.clearlyDistinct(kit("#C21522", "#C21522"), kit("#F7F7F7", "#F7F7F7"))).isTrue();
    }

    @Test
    void aClearlyDistinctShirtDoesNotLeanOnTheBorder() {
        assertThat(KitContrast.clearlyDistinct(kit("#C21522", "#C21522"), kit("#FE080A", "#F7F7F7"))).isFalse();
    }

    private static FixtureLineups.Kit kit(String shirt, String border) {
        return new FixtureLineups.Kit(new FixtureLineups.KitColors(shirt, "#FAFAFA", border), null);
    }
}
