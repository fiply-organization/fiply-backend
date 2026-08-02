package com.typer.football;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class QualificationZoneTest {

    @ParameterizedTest
    @CsvSource({
            "'Promotion - Champions League (Group Stage: )',CHAMPIONS_LEAGUE",
            "'Promotion - Europa League (Group Stage: )',EUROPA_LEAGUE",
            "'Promotion - Europa Conference League (Qualification: )',CONFERENCE_LEAGUE",
            "'Relegation - Segunda Division',RELEGATION",
            "'Promotion - Serie A',PROMOTION",
            "'Best third-placed team',NONE"
    })
    void fromDescription_mapsApiFootballWording(String description, QualificationZone expected) {
        assertThat(QualificationZone.fromDescription(description)).isEqualTo(expected);
    }

    @Test
    void fromDescription_missingDescriptionIsNoZone() {
        assertThat(QualificationZone.fromDescription(null)).isEqualTo(QualificationZone.NONE);
        assertThat(QualificationZone.fromDescription("  ")).isEqualTo(QualificationZone.NONE);
    }

    @Test
    void fromDescription_conferenceLeagueWinsOverEuropaLeague() {
        assertThat(QualificationZone.fromDescription("Promotion - UEFA Europa Conference League"))
                .isEqualTo(QualificationZone.CONFERENCE_LEAGUE);
    }
}
