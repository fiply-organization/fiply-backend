package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.CompetitionFixture;
import com.fiply.predictions.internal.FixtureFilter;
import com.fiply.predictions.internal.PredictionQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CompetitionFixturesControllerTest {

    @Mock
    PredictionQueryService queryService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new CompetitionFixturesController(queryService))
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void fixtures_bindsParamsAndReturnsCards() throws Exception {
        UUID groupId = UUID.randomUUID();
        OffsetDateTime kickoff = OffsetDateTime.parse("2026-07-06T18:00:00Z");
        when(queryService.competitionFixtures(eq(1001L), eq(LocalDate.parse("2026-07-06")), eq(FixtureFilter.LIVE),
                eq(groupId), isNull()))
                .thenReturn(List.of(new CompetitionFixture(
                        555L, 1001L,
                        new CompetitionFixture.TeamCard(10L, "Home", "HOM", "h"),
                        new CompetitionFixture.TeamCard(20L, "Away", "AWY", "a"),
                        kickoff, kickoff, "live", 45, 2, "FIRST_HALF",
                        new CompetitionFixture.Score(1, 0, null, null), "Regular Season - 12", null, null, null)));

        mockMvc.perform(get("/api/competitions/1001/fixtures")
                        .param("date", "2026-07-06")
                        .param("status", "LIVE")
                        .param("groupId", groupId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fixtureId").value(555))
                .andExpect(jsonPath("$[0].status").value("live"))
                .andExpect(jsonPath("$[0].liveMinute").value(45))
                .andExpect(jsonPath("$[0].liveExtraMinute").value(2))
                .andExpect(jsonPath("$[0].livePeriod").value("FIRST_HALF"))
                .andExpect(jsonPath("$[0].home.code").value("HOM"))
                .andExpect(jsonPath("$[0].away.code").value("AWY"));
    }

    @Test
    void fixtures_countTheDayInThePhonesZoneWhenItSendsOne() throws Exception {
        when(queryService.competitionFixtures(eq(1001L), eq(LocalDate.parse("2026-07-06")), isNull(), isNull(),
                eq(ZoneId.of("America/New_York")))).thenReturn(List.of());

        mockMvc.perform(get("/api/competitions/1001/fixtures")
                        .param("date", "2026-07-06")
                        .param("zone", "America/New_York"))
                .andExpect(status().isOk());

        verify(queryService).competitionFixtures(1001L, LocalDate.parse("2026-07-06"), null, null,
                ZoneId.of("America/New_York"));
    }

    @Test
    void fixtures_anUnknownZoneIsTheCallersMistake() throws Exception {
        mockMvc.perform(get("/api/competitions/1001/fixtures")
                        .param("date", "2026-07-06")
                        .param("zone", "Mars/Olympus"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(queryService);
    }
}
