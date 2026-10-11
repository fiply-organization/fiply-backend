package com.fiply.predictions.internal.web;

import com.fiply.shared.game.CardsBucket;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class SavePredictionRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void startValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void stopValidator() {
        if (factory != null) {
            factory.close();
        }
    }

    private static List<String> complaintsAbout(Integer homeGoals, Integer awayGoals, Long scorer,
                                                Long assist, CardsBucket cards) {
        return validator.validate(new SavePredictionRequest(homeGoals, awayGoals, scorer, assist, cards))
                .stream()
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toList());
    }

    @Test
    void halfAScoreIsOneMistakeNotTwo() {
        assertThat(complaintsAbout(null, 1, null, null, null))
                .as("the player did try to bet, so telling them they placed no bet is noise")
                .containsExactly("homeGoals and awayGoals must be sent together");
    }

    @Test
    void theOtherHalfOfTheScoreReadsTheSameWay() {
        assertThat(complaintsAbout(2, null, null, null, null))
                .containsExactly("homeGoals and awayGoals must be sent together");
    }

    @Test
    void anEmptyBodyIsTheOneCaseThatReallyCarriesNoBet() {
        assertThat(complaintsAbout(null, null, null, null, null))
                .containsExactly("at least one bet is required");
    }

    @Test
    void aScorerOnTheirOwnIsAValidBet() {
        assertThat(complaintsAbout(null, null, 4003L, null, null)).isEmpty();
    }

    @Test
    void anAssistOnItsOwnIsAValidBetToo() {
        assertThat(complaintsAbout(null, null, null, 4001L, null))
                .as("the fifth branch of the predicate, and the one a copy-paste slip would drop next")
                .isEmpty();
    }

    @Test
    void aCardsBucketOnItsOwnIsAValidBet() {
        assertThat(complaintsAbout(null, null, null, null, CardsBucket.NONE)).isEmpty();
    }

    @Test
    void aCompleteScoreIsAValidBet() {
        assertThat(complaintsAbout(2, 1, null, null, null)).isEmpty();
    }

    @Test
    void anAbsurdScoreIsRefusedBeforeItReachesTheDatabase() {
        assertThat(complaintsAbout(2_000_000_000, 0, null, null, null))
                .as("an integer column takes it happily and the match card then shows it to everybody")
                .containsExactlyInAnyOrder("goals must not exceed 99");
    }
}
