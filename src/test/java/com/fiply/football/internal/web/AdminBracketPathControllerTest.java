package com.fiply.football.internal.web;

import com.fiply.football.FootballApi;
import com.fiply.football.KnockoutRound;
import com.fiply.football.SeasonInfo;
import com.fiply.football.internal.BracketPathRejectedException;
import com.fiply.football.internal.BracketPaths;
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
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AdminBracketPathControllerTest {

    private static final String URL = "/api/admin/competitions/2/seasons/2025/bracket-path";
    private static final String BODY = "{\"round\":\"SEMI_FINALS\",\"ties\":["
            + "{\"firstTeamApiId\":1,\"secondTeamApiId\":2},{\"firstTeamApiId\":3,\"secondTeamApiId\":4}]}";

    @Mock
    BracketPaths bracketPaths;

    @Mock
    FootballApi footballApi;

    @Mock
    AdminActions adminActions;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminBracketPathController(bracketPaths, footballApi, adminActions))
                .setControllerAdvice(new FootballExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    private void seasonExists() {
        when(footballApi.season(2L, 2025)).thenReturn(Optional.of(mock(SeasonInfo.class)));
    }

    @Test
    void aPathIsStoredAndEchoed() throws Exception {
        seasonExists();
        when(bracketPaths.replace(anyLong(), anyInt(), any())).thenAnswer(call -> call.getArgument(2));

        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.round").value("SEMI_FINALS"))
                .andExpect(jsonPath("$.ties[1].firstTeamApiId").value(3));
        verify(bracketPaths).replace(2L, 2025, new BracketPaths.Path(KnockoutRound.SEMI_FINALS,
                List.of(new BracketPaths.Pair(1, 2), new BracketPaths.Pair(3, 4))));
    }

    @Test
    void aPathThatDoesNotFitTheDrawIs422() throws Exception {
        seasonExists();
        when(bracketPaths.replace(anyLong(), anyInt(), any()))
                .thenThrow(new BracketPathRejectedException("No SEMI_FINALS tie between teams 1 and 2"));

        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("No SEMI_FINALS tie between teams 1 and 2"));
    }

    @Test
    void aPathWithoutItsRoundIs400() throws Exception {
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content("{\"ties\":[]}"))
                .andExpect(status().isBadRequest());
        verify(bracketPaths, never()).replace(anyLong(), anyInt(), any());
    }

    @Test
    void aSeasonWithoutAPathIs404() throws Exception {
        seasonExists();
        when(bracketPaths.find(2L, 2025)).thenReturn(Optional.empty());

        mockMvc.perform(get(URL)).andExpect(status().isNotFound());
    }

    @Test
    void anUnknownSeasonIs404() throws Exception {
        when(footballApi.season(2L, 2025)).thenReturn(Optional.empty());

        mockMvc.perform(delete(URL)).andExpect(status().isNotFound());
        verify(bracketPaths, never()).clear(anyLong(), anyInt());
    }

    @Test
    void removingThePathIs204() throws Exception {
        seasonExists();

        mockMvc.perform(delete(URL)).andExpect(status().isNoContent());
        verify(bracketPaths).clear(2L, 2025);
        verify(adminActions).record("CLEAR_BRACKET_PATH", "SEASON", "2:2025", null);
    }
}
