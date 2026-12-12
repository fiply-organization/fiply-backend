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
        return complaintsAbout(new SavePredictionRequest(homeGoals, awayGoals, scorer, null, assist, null, cards));
    }

    private static List<String> complaintsAbout(SavePredictionRequest request) {
        return validator.validate(request)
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
    void noScorerOnItsOwnIsAValidBet() {
        assertThat(complaintsAbout(new SavePredictionRequest(null, null, null, true, null, null, null))).isEmpty();
    }

    @Test
    void noAssistOnItsOwnIsAValidBet() {
        assertThat(complaintsAbout(new SavePredictionRequest(null, null, null, null, null, true, null))).isEmpty();
    }

    @Test
    void falseNobodyFlagsAreNoBetAtAll() {
        assertThat(complaintsAbout(new SavePredictionRequest(null, null, null, false, null, false, null)))
                .containsExactly("at least one bet is required");
    }

    @Test
    void aScorerAndNoScorerTogetherAreRefused() {
        assertThat(complaintsAbout(new SavePredictionRequest(null, null, 4003L, true, null, null, null)))
                .containsExactly("scorerPlayerId and noScorer must not be sent together");
    }

    @Test
    void anAssistAndNoAssistTogetherAreRefused() {
        assertThat(complaintsAbout(new SavePredictionRequest(null, null, null, null, 4001L, true, null)))
                .containsExactly("assistPlayerId and noAssist must not be sent together");
    }

    @Test
    void aCardsBucketOnItsOwnIsAValidBet() {
        assertThat(complaintsAbout(null, null, null, null, CardsBucket.TWO_TO_FOUR)).isEmpty();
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
