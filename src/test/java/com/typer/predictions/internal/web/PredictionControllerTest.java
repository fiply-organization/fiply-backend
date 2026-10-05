package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionFixture;
import com.typer.predictions.internal.InvalidPredictionException;
import com.typer.predictions.internal.MatchRankingService;
import com.typer.predictions.internal.MyPrediction;
import com.typer.predictions.internal.PredictionCommandService;
import com.typer.predictions.internal.PredictionComparisonService;
import com.typer.predictions.internal.PredictionDistributionService;
import com.typer.predictions.internal.PredictionLockedException;
import com.typer.predictions.internal.PredictionQueryService;
import com.typer.predictions.internal.PredictionSummary;
import com.typer.shared.game.CardsBucket;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PredictionControllerTest {

    @Mock
    PredictionCommandService commandService;

    @Mock
    PredictionQueryService queryService;

    @Mock
    PredictionDistributionService distributionService;

    @Mock
    MatchRankingService rankingService;

    @Mock
    PredictionComparisonService comparisonService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new PredictionController(commandService, queryService, distributionService, rankingService, comparisonService))
                .setControllerAdvice(new PredictionExceptionHandler())
                .setValidator(validator)
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void savePrediction_returnsSummary() throws Exception {
        when(commandService.savePrediction(eq(555L), any()))
                .thenReturn(new PredictionSummary(555L, 2, 4, "2:1", false, null));

        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"homeGoals\":2,\"awayGoals\":1,\"cardsBucket\":\"FIVE_OR_MORE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exactScoreLabel").value("2:1"))
                .andExpect(jsonPath("$.betsPlaced").value(2))
                .andExpect(jsonPath("$.betsTotal").value(4));
    }

    @Test
    void savePrediction_locked_returnsConflict() throws Exception {
        when(commandService.savePrediction(eq(555L), any()))
                .thenThrow(new PredictionLockedException(555L));

        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"homeGoals\":2,\"awayGoals\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void savePrediction_concurrentInsertConflict_returnsConflict() throws Exception {
        when(commandService.savePrediction(eq(555L), any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"homeGoals\":2,\"awayGoals\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void savePrediction_invalidPlayer_returnsUnprocessable() throws Exception {
        when(commandService.savePrediction(eq(555L), any()))
                .thenThrow(new InvalidPredictionException("Player 999 is not in either squad"));

        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"homeGoals\":1,\"awayGoals\":0,\"scorerPlayerId\":999}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value("Player 999 is not in either squad"));
    }

    @Test
    void savePrediction_scorerWithoutScore_returnsSummary() throws Exception {
        when(commandService.savePrediction(eq(555L), any()))
                .thenReturn(new PredictionSummary(555L, 1, 4, null, false, null));

        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scorerPlayerId\":4003}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.betsPlaced").value(1))
                .andExpect(jsonPath("$.exactScoreLabel").doesNotExist());
    }

    @Test
    void savePrediction_halfFilledScore_returnsBadRequest() throws Exception {
        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"awayGoals\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void savePrediction_noBetAtAll_returnsBadRequest() throws Exception {
        mockMvc.perform(put("/api/fixtures/555/prediction")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void myPrediction_returnsPrediction() throws Exception {
        when(queryService.myPrediction(555L)).thenReturn(new MyPrediction(
                555L, false, new MyPrediction.ExactScoreView(2, 1), 4003L, null, CardsBucket.ONE_TO_FOUR, List.of(),
                new MyPrediction.PickedPlayer(4003L, "Robert Lewandowski", "https://img/4003.png"), null,
                new CompetitionFixture.Summary(3, 4, "2:1", false, null, null)));

        mockMvc.perform(get("/api/fixtures/555/my-prediction"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locked").value(false))
                .andExpect(jsonPath("$.exactScore.home").value(2))
                .andExpect(jsonPath("$.scorerPlayerId").value(4003))
                .andExpect(jsonPath("$.scorer.name").value("Robert Lewandowski"))
                .andExpect(jsonPath("$.summary.betsTotal").value(4));
    }
}
