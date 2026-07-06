package com.typer.football.internal.web;

import com.typer.football.CompetitionDayCount;
import com.typer.football.FootballApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CompetitionControllerTest {

    @Mock
    FootballApi footballApi;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CompetitionController(footballApi))
                .setControllerAdvice(new FootballExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void counts_returnsCountsForDate() throws Exception {
        when(footballApi.fixtureCounts(LocalDate.parse("2026-07-06")))
                .thenReturn(List.of(new CompetitionDayCount(1001L, 3)));

        mockMvc.perform(get("/api/competitions/counts").param("date", "2026-07-06"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].leagueApiId").value(1001))
                .andExpect(jsonPath("$[0].matchCount").value(3));
    }

    @Test
    void counts_missingDate_returnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/competitions/counts"))
                .andExpect(status().isBadRequest());
    }
}
