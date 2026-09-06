package com.typer.football.internal.web;

import com.typer.football.CompetitionInfo;
import com.typer.football.FootballApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SportControllerTest {

    @Mock
    FootballApi footballApi;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new SportController(footballApi))
                .setControllerAdvice(new FootballExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void sports_listsFootballAsAvailable() throws Exception {
        mockMvc.perform(get("/api/sports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("football"))
                .andExpect(jsonPath("$[0].available").value(true));
    }

    @Test
    void competitions_returnsFootballCompetitions() throws Exception {
        when(footballApi.competitions()).thenReturn(List.of(
                new CompetitionInfo(1001L, "Mock League A", "League", "logoA", "Mockland", "flagA", 2026,
                        "26/27", true, false, false)
        ));

        mockMvc.perform(get("/api/sports/football/competitions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].apiId").value(1001))
                .andExpect(jsonPath("$[0].name").value("Mock League A"))
                .andExpect(jsonPath("$[0].seasonYear").value(2026))
                .andExpect(jsonPath("$[0].seasonLabel").value("26/27"));
    }

    @Test
    void competitions_unknownSport_returnsNotFound() throws Exception {
        mockMvc.perform(get("/api/sports/basketball/competitions"))
                .andExpect(status().isNotFound());
    }
}
