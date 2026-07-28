package com.typer.football.internal.web;

import com.typer.football.CompetitionDayCount;
import com.typer.football.CompetitionLeaders;
import com.typer.football.FootballApi;
import com.typer.football.PlayerCandidate;
import com.typer.football.QualificationZone;
import com.typer.football.StandingRow;
import com.typer.football.TeamInfo;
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

    @Test
    void standings_returnsTableRowsWithZones() throws Exception {
        when(footballApi.standings(1001L)).thenReturn(List.of(
                new StandingRow(1, new TeamInfo(2001L, "FC Barcelona", "FCB", "logo"), null,
                        20, 13, 3, 4, 35, 18, 17, 42, "WWDLW",
                        QualificationZone.CHAMPIONS_LEAGUE, "Promotion - Champions League (Group Stage: )"),
                new StandingRow(10, new TeamInfo(2010L, "Levante", "LEV", "logo"), null,
                        20, 3, 4, 13, 12, 40, -28, 13, "LLDLL",
                        QualificationZone.RELEGATION, "Relegation - Segunda Division")));

        mockMvc.perform(get("/api/competitions/1001/standings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].rank").value(1))
                .andExpect(jsonPath("$[0].team.code").value("FCB"))
                .andExpect(jsonPath("$[0].points").value(42))
                .andExpect(jsonPath("$[0].zone").value("CHAMPIONS_LEAGUE"))
                .andExpect(jsonPath("$[1].zone").value("RELEGATION"))
                .andExpect(jsonPath("$[1].goalsDiff").value(-28));
    }

    @Test
    void leaders_returnsTopScorersAndAssists() throws Exception {
        TeamInfo barcelona = new TeamInfo(2001L, "FC Barcelona", "FCB", "logo");
        when(footballApi.competitionLeaders(1001L)).thenReturn(new CompetitionLeaders(
                List.of(new CompetitionLeaders.PlayerLeader(7001L, "R. Lewandowski", "photo", barcelona, 26)),
                List.of(new CompetitionLeaders.PlayerLeader(7002L, "Pedri", "photo", barcelona, 13)),
                List.of(new CompetitionLeaders.PlayerLeader(7003L, "Joan Garcia", "photo", barcelona, 12)),
                List.of(new CompetitionLeaders.PlayerLeader(7004L, "Pau Cubarsi", "photo", barcelona, 10))));

        mockMvc.perform(get("/api/competitions/1001/leaders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topScorers[0].name").value("R. Lewandowski"))
                .andExpect(jsonPath("$.topScorers[0].value").value(26))
                .andExpect(jsonPath("$.topScorers[0].team.code").value("FCB"))
                .andExpect(jsonPath("$.topAssists[0].name").value("Pedri"))
                .andExpect(jsonPath("$.topAssists[0].value").value(13))
                .andExpect(jsonPath("$.topCleanSheetsGoalkeepers[0].name").value("Joan Garcia"))
                .andExpect(jsonPath("$.topCleanSheetsGoalkeepers[0].value").value(12))
                .andExpect(jsonPath("$.topCleanSheetsDefenders[0].name").value("Pau Cubarsi"));
    }

    @Test
    void players_passesSearchThroughAndReturnsCandidates() throws Exception {
        when(footballApi.competitionPlayers(1001L, "lew")).thenReturn(List.of(
                new PlayerCandidate(7001L, "R. Lewandowski", "Attacker", 9, "photo", 2001L, 26, 7)));

        mockMvc.perform(get("/api/competitions/1001/players").param("search", "lew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].apiId").value(7001))
                .andExpect(jsonPath("$[0].seasonGoals").value(26));
    }

    @Test
    void players_withoutSearch_passesNull() throws Exception {
        when(footballApi.competitionPlayers(1001L, null)).thenReturn(List.of());

        mockMvc.perform(get("/api/competitions/1001/players"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void teams_returnsCompetitionTeams() throws Exception {
        when(footballApi.competitionTeams(1001L, null)).thenReturn(List.of(
                new TeamInfo(2001L, "FC Barcelona", "FCB", "logo")));

        mockMvc.perform(get("/api/competitions/1001/teams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("FC Barcelona"))
                .andExpect(jsonPath("$[0].code").value("FCB"));
    }

    @Test
    void standings_competitionWithoutTable_returnsEmptyList() throws Exception {
        when(footballApi.standings(2002L)).thenReturn(List.of());

        mockMvc.perform(get("/api/competitions/2002/standings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}
