package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.CompetitionFixture;
import com.fiply.predictions.internal.InvalidCursorException;
import com.fiply.predictions.internal.PredictionHistory;
import com.fiply.predictions.internal.PredictionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MePredictionsControllerTest {

    @Mock
    PredictionQueryService predictionQueryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new MePredictionsController(predictionQueryService))
                .setControllerAdvice(new PredictionExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void history_returnsMatchCardsAndTheNextCursor() throws Exception {
        when(predictionQueryService.history(null, null, null, null, null)).thenReturn(new PredictionHistory(List.of(card()), 128, "1:903"));

        mockMvc.perform(get("/api/me/predictions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rows[0].fixtureId").value(903))
                .andExpect(jsonPath("$.rows[0].prediction.betsPlaced").value(2))
                .andExpect(jsonPath("$.nextCursor").value("1:903"));
    }

    @Test
    void history_passesLimitAndCursorThrough() throws Exception {
        when(predictionQueryService.history(null, null, null, 5, "1:903")).thenReturn(new PredictionHistory(List.of(), 0, null));

        mockMvc.perform(get("/api/me/predictions").param("limit", "5").param("cursor", "1:903"))
                .andExpect(status().isOk());

        verify(predictionQueryService).history(null, null, null, 5, "1:903");
    }

    @Test
    void history_passesTheStartedFilterThrough() throws Exception {
        when(predictionQueryService.history(null, null, true, null, null)).thenReturn(new PredictionHistory(List.of(), 0, null));

        mockMvc.perform(get("/api/me/predictions").param("started", "true"))
                .andExpect(status().isOk());

        verify(predictionQueryService).history(null, null, true, null, null);
    }

    @Test
    void history_passesCompetitionAndSeasonFiltersThrough() throws Exception {
        when(predictionQueryService.history(39L, 2025, null, null, null)).thenReturn(new PredictionHistory(List.of(), 0, null));

        mockMvc.perform(get("/api/me/predictions").param("leagueApiId", "39").param("season", "2025"))
                .andExpect(status().isOk());

        verify(predictionQueryService).history(39L, 2025, null, null, null);
    }

    @Test
    void history_madeUpCursor_returns400() throws Exception {
        when(predictionQueryService.history(null, null, null, null, "nonsense")).thenThrow(new InvalidCursorException("nonsense"));

        mockMvc.perform(get("/api/me/predictions").param("cursor", "nonsense"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    private static CompetitionFixture card() {
        return new CompetitionFixture(903, 1001,
                new CompetitionFixture.TeamCard(1, "Home FC", "HOM", "home.png"),
                new CompetitionFixture.TeamCard(2, "Away FC", "AWA", "away.png"),
                OffsetDateTime.of(2026, 8, 20, 18, 0, 0, 0, ZoneOffset.UTC),
                OffsetDateTime.of(2026, 8, 20, 18, 0, 0, 0, ZoneOffset.UTC),
                "finished", null, null, null,
                new CompetitionFixture.Score(2, 1, null, null),
                "Regular Season - 12",
                new CompetitionFixture.Summary(2, 4, "2:1", true, 3, 1), List.of(), null);
    }
}
