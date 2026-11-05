package com.fiply.football;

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

    @ParameterizedTest
    @CsvSource({
            "'Promotion - World Cup (Play Offs)',KNOCKOUT_DIRECT",
            "'Round of 32',KNOCKOUT_DIRECT",
            "'Promotion - Euro (Play Offs: 1/8-finals)',KNOCKOUT_DIRECT",
            "'Ranking of third-placed teams',BEST_THIRD",
            "'Relegation Playoffs',RELEGATION",
            "'Relegation',RELEGATION"
    })
    void fromGroupDescription_readsTheWordingOfRealTournaments(String description, QualificationZone expected) {
        assertThat(QualificationZone.fromGroupDescription(description)).isEqualTo(expected);
    }

    @Test
    void fromGroupDescription_noDescriptionMeansOut() {
        assertThat(QualificationZone.fromGroupDescription(null))
                .as("the World Cup 2026 groups leave the sides that went home without a description")
                .isEqualTo(QualificationZone.ELIMINATED);
    }

    @ParameterizedTest
    @CsvSource({
            "'Promotion - Champions League (Knockout Stage)',KNOCKOUT_DIRECT",
            "'Promotion - Champions League (Play-offs: 1/16-finals)',KNOCKOUT_PLAYOFF",
            "'Play-off Round',KNOCKOUT_PLAYOFF",
            "'Promotion - Champions League (Play Offs: 1/8-finals)',KNOCKOUT_DIRECT",
            "'Promotion - Champions League (Play Offs: 1/16-finals)',KNOCKOUT_PLAYOFF",
            "'Promotion - Europa League (Play Offs: 1/8-finals)',KNOCKOUT_DIRECT",
            "'Promotion - Conference League (Play Offs: 1/16-finals)',KNOCKOUT_PLAYOFF"
    })
    void fromLeaguePhaseDescription_bandsByHowFarTheRowGoesInItsOwnCompetition(String description,
                                                                              QualificationZone expected) {
        assertThat(QualificationZone.fromLeaguePhaseDescription(description)).isEqualTo(expected);
    }

    @Test
    void fromLeaguePhaseDescription_noDescriptionMeansEliminatedRatherThanUnclassified() {
        assertThat(QualificationZone.fromLeaguePhaseDescription(null))
                .as("the provider says nothing about the bottom of a league phase, and nothing is the "
                        + "answer: those clubs are out")
                .isEqualTo(QualificationZone.ELIMINATED);
        assertThat(QualificationZone.fromLeaguePhaseDescription("  ")).isEqualTo(QualificationZone.ELIMINATED);
    }

    @Test
    void fromLeaguePhaseDescription_wordingWeDoNotRecogniseFallsOutOfTheKnockout() {
        assertThat(QualificationZone.fromLeaguePhaseDescription("Something the provider changed"))
                .as("a band we cannot read must fail visibly in one place, not land in a domestic zone "
                        + "that means something else entirely")
                .isEqualTo(QualificationZone.ELIMINATED);
    }
}
