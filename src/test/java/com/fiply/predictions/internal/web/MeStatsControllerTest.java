package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.CompetitionAccuracy;
import com.fiply.predictions.internal.ProfileStats;
import com.fiply.predictions.internal.ProfileStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class MeStatsControllerTest {

    @Mock
    ProfileStatsService profileStatsService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new MeStatsController(profileStatsService))
                .setControllerAdvice(new PredictionExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void stats_defaultsToFootball() throws Exception {
        when(profileStatsService.stats()).thenReturn(new ProfileStats(156, 0.57, 88, 2340, 7));

        mockMvc.perform(get("/api/me/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.predictions").value(156))
                .andExpect(jsonPath("$.accuracy").value(0.57))
                .andExpect(jsonPath("$.wonPredictions").value(88))
                .andExpect(jsonPath("$.points").value(2340))
                .andExpect(jsonPath("$.longestPointsStreak").value(7));
    }

    @Test
    void stats_nothingSettledYet_reportsNullAccuracy() throws Exception {
        when(profileStatsService.stats()).thenReturn(new ProfileStats(4, null, 0, 0, 0));

        mockMvc.perform(get("/api/me/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accuracy").doesNotExist());
    }

    @Test
    void stats_unknownSport_returns400AndAsksNothing() throws Exception {
        mockMvc.perform(get("/api/me/stats").param("sport", "basketball"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("Unknown sport: basketball"));

        verifyNoInteractions(profileStatsService);
    }

    @Test
    void competitions_listsBarsBestFirst() throws Exception {
        when(profileStatsService.competitionAccuracy()).thenReturn(List.of(
                new CompetitionAccuracy(140, "La Liga", "laliga.png", 1.0, 12, 12, 0),
                new CompetitionAccuracy(39, "Premier League", "pl.png", 0.85, 20, 14, 0)));

        mockMvc.perform(get("/api/me/stats/competitions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("La Liga"))
                .andExpect(jsonPath("$[0].accuracy").value(1.0))
                .andExpect(jsonPath("$[1].predictions").value(20))
                .andExpect(jsonPath("$[1].wonPredictions").value(14));
    }
}
