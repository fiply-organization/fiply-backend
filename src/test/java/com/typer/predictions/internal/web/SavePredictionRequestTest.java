package com.typer.predictions.internal.web;

import com.typer.shared.game.CardsBucket;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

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
        factory.close();
    }

    private static Set<String> complaintsAbout(Integer homeGoals, Integer awayGoals, Long scorer,
                                               Long assist, CardsBucket cards) {
        return validator.validate(new SavePredictionRequest(homeGoals, awayGoals, scorer, assist, cards))
                .stream()
                .map(ConstraintViolation::getMessage)
                .collect(java.util.stream.Collectors.toSet());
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
    void aLoneBonusBetIsPerfectlyValid() {
        assertThat(complaintsAbout(null, null, 4003L, null, null)).isEmpty();
        assertThat(complaintsAbout(null, null, null, null, CardsBucket.NONE)).isEmpty();
        assertThat(complaintsAbout(2, 1, null, null, null)).isEmpty();
    }
}
