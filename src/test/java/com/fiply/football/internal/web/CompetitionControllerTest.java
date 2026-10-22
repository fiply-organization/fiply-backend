package com.fiply.football.internal.web;

import com.fiply.football.CompetitionLeaders;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.QualificationZone;
import com.fiply.football.SeasonInfo;
import com.fiply.football.StandingRow;
import com.fiply.football.TeamCandidate;
import com.fiply.football.TeamInfo;
import com.fiply.shared.game.SeasonMarketType;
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
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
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
    void standings_returnsTableRowsWithZones() throws Exception {
        when(footballApi.standings(1001L, null)).thenReturn(List.of(
                new StandingRow(1, new TeamInfo(2001L, "FC Barcelona", "FCB", "logo", null), null,
                        20, 13, 3, 4, 35, 18, 17, 42, "WWDLW",
                        QualificationZone.CHAMPIONS_LEAGUE, "Promotion - Champions League (Group Stage: )"),
                new StandingRow(10, new TeamInfo(2010L, "Levante", "LEV", "logo", null), null,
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
    void standings_ofAPastSeasonPassTheSeasonOn() throws Exception {
        when(footballApi.season(1001L, 2025)).thenReturn(Optional.of(mock(SeasonInfo.class)));
        when(footballApi.standings(1001L, 2025)).thenReturn(List.of(
                new StandingRow(1, new TeamInfo(2002L, "Real Madrid", "REA", "logo", null), null,
                        38, 26, 6, 6, 80, 30, 50, 84, "WWWWD", QualificationZone.CHAMPIONS_LEAGUE, null)));

        mockMvc.perform(get("/api/competitions/1001/standings").param("season", "2025"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].team.code").value("REA"))
                .andExpect(jsonPath("$[0].points").value(84));
    }

    @Test
    void aSeasonTheCompetitionNeverHadIsNotFound() throws Exception {
        when(footballApi.season(1001L, 1990)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/competitions/1001/standings").param("season", "1990"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/competitions/1001/bracket").param("season", "1990"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/competitions/1001/leaders").param("season", "1990"))
                .andExpect(status().isNotFound());
        verify(footballApi, never()).standings(anyLong(), any());
        verify(footballApi, never()).bracket(anyLong(), any());
        verify(footballApi, never()).competitionLeaders(anyLong(), any());
    }

    @Test
    void leaders_returnsTopScorersAndAssists() throws Exception {
        TeamInfo barcelona = new TeamInfo(2001L, "FC Barcelona", "FCB", "logo", null);
        when(footballApi.competitionLeaders(1001L, null)).thenReturn(new CompetitionLeaders(
                List.of(new CompetitionLeaders.PlayerLeader(7001L, "R. Lewandowski", "photo", barcelona, 26, null, null)),
                List.of(new CompetitionLeaders.PlayerLeader(7002L, "Pedri", "photo", barcelona, 13, null, null)),
                List.of(new CompetitionLeaders.PlayerLeader(7003L, "Joan Garcia", "photo", barcelona, 12, null, null)),
                List.of(new CompetitionLeaders.PlayerLeader(7004L, "Pau Cubarsi", "photo", barcelona, 10, null, null))));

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
        when(footballApi.competitionPlayers(1001L, "lew", null)).thenReturn(List.of(
                new PlayerCandidate(7001L, "R. Lewandowski", "Attacker", 9, "photo", 2001L, 26, 7, 0, "26/27", null, null, null)));

        mockMvc.perform(get("/api/competitions/1001/players").param("search", "lew"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].apiId").value(7001))
                .andExpect(jsonPath("$[0].seasonGoals").value(26))
                .andExpect(jsonPath("$[0].seasonLabel").value("26/27"));
    }

    @Test
    void players_withoutSearch_passesNull() throws Exception {
        when(footballApi.competitionPlayers(1001L, null, null)).thenReturn(List.of());

        mockMvc.perform(get("/api/competitions/1001/players"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void players_forACleanSheetMarket_asksForThatMarketsCandidates() throws Exception {
        when(footballApi.competitionPlayers(1001L, null, SeasonMarketType.MOST_CLEAN_SHEETS_GK))
                .thenReturn(List.of(new PlayerCandidate(
                        8001L, "M. ter Stegen", "Goalkeeper", 1, "photo", 2001L, null, null, 12, "26/27", null, null, null)));

        mockMvc.perform(get("/api/competitions/1001/players").param("market", "MOST_CLEAN_SHEETS_GK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].position").value("Goalkeeper"))
                .andExpect(jsonPath("$[0].seasonCleanSheets").value(12));
    }

    @Test
    void players_forATeamMarket_isRefused() throws Exception {
        mockMvc.perform(get("/api/competitions/1001/players").param("market", "COMPETITION_WINNER"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(footballApi);
    }

    @Test
    void teams_returnsCompetitionTeamsWithTablePosition() throws Exception {
        when(footballApi.competitionTeams(1001L, null, null)).thenReturn(List.of(
                new TeamCandidate(2001L, "FC Barcelona", "FCB", "logo", 1, "26/27", null, null)));

        mockMvc.perform(get("/api/competitions/1001/teams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("FC Barcelona"))
                .andExpect(jsonPath("$[0].code").value("FCB"))
                .andExpect(jsonPath("$[0].seasonRank").value(1))
                .andExpect(jsonPath("$[0].seasonLabel").value("26/27"));
    }

    @Test
    void teams_cupWithoutTable_returnsNullRank() throws Exception {
        when(footballApi.competitionTeams(2002L, null, null)).thenReturn(List.of(
                new TeamCandidate(2001L, "FC Barcelona", "FCB", "logo", null, "2026", null, null)));

        mockMvc.perform(get("/api/competitions/2002/teams"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].seasonRank").doesNotExist());
    }

    @Test
    void standings_competitionWithoutTable_returnsEmptyList() throws Exception {
        when(footballApi.standings(2002L, null)).thenReturn(List.of());

        mockMvc.perform(get("/api/competitions/2002/standings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}
