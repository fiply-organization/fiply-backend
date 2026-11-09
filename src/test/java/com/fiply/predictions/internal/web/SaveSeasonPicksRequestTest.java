package com.fiply.predictions.internal.web;

import com.fiply.shared.game.SeasonMarketType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SaveSeasonPicksRequestTest {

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

    private static List<String> complaintsAbout(SaveSeasonPicksRequest.Pick... picks) {
        return validator.validate(new SaveSeasonPicksRequest(Arrays.asList(picks))).stream()
                .map(ConstraintViolation::getMessage)
                .toList();
    }

    @Test
    void aNullPickIsRejectedInsteadOfReachingTheService() {
        assertThat(complaintsAbout(new SaveSeasonPicksRequest.Pick(SeasonMarketType.COMPETITION_WINNER, 33L, null),
                null))
                .containsExactly("a pick must not be null");
    }

    @Test
    void theFieldsOfEachPickAreStillValidated() {
        assertThat(complaintsAbout(new SaveSeasonPicksRequest.Pick(null, -1L, null)))
                .containsExactlyInAnyOrder("market type is required", "teamApiId must be positive");
    }
}
