package com.fiply.football.internal.web;

import com.fiply.football.FixtureEventInfo;
import com.fiply.football.FixtureForm;
import com.fiply.football.FixtureInfo;
import com.fiply.football.FixtureLineups;
import com.fiply.football.FixtureStatus;
import com.fiply.football.MatchPeriod;
import com.fiply.football.FootballApi;
import com.fiply.football.PlayerCandidate;
import com.fiply.football.TeamInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class FixtureControllerTest {

    private static final OffsetDateTime KICKOFF = OffsetDateTime.parse("2026-07-06T18:00:00Z");

    @Mock
    FootballApi footballApi;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new FixtureController(footballApi))
                .setControllerAdvice(new FootballExceptionHandler())
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void fixture_returnsDetailWithLockTimeEqualToKickoff() throws Exception {
        when(footballApi.fixture(555L)).thenReturn(Optional.of(fixtureInfo(555L)));

        mockMvc.perform(get("/api/fixtures/555"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.apiId").value(555))
                .andExpect(jsonPath("$.kickoffAt").value("2026-07-06T18:00:00Z"))
                .andExpect(jsonPath("$.lockTime").value("2026-07-06T18:00:00Z"))
                .andExpect(jsonPath("$.home.name").value("Home"))
                .andExpect(jsonPath("$.home.code").value("HOM"))
                .andExpect(jsonPath("$.away.code").value("AWY"));
    }

    @Test
    void fixture_unknown_returnsNotFound() throws Exception {
        when(footballApi.fixture(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/fixtures/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void players_ranksByAttackingOutputThenPositionThenNumber() throws Exception {
        when(footballApi.fixtureSquads(555L)).thenReturn(Optional.of(List.of(
                candidate(1L, "Keeper", "Goalkeeper", 1, 0, 0),
                candidate(2L, "Defender", "Defender", 4, 0, 0),
                candidate(3L, "Striker", "Attacker", 9, 5, 2),
                candidate(4L, "Playmaker", "Midfielder", 8, 1, 6)
        )));

        mockMvc.perform(get("/api/fixtures/555/players"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].apiId").value(3))
                .andExpect(jsonPath("$[1].apiId").value(4))
                .andExpect(jsonPath("$[2].apiId").value(2))
                .andExpect(jsonPath("$[3].apiId").value(1));
    }

    @Test
    void players_search_filtersByNameIgnoringCase() throws Exception {
        when(footballApi.fixtureSquads(555L)).thenReturn(Optional.of(List.of(
                candidate(1L, "Keeper", "Goalkeeper", 1, 0, 0),
                candidate(3L, "Striker", "Attacker", 9, 5, 2),
                candidate(4L, "Playmaker", "Midfielder", 8, 1, 6)
        )));

        mockMvc.perform(get("/api/fixtures/555/players").param("search", "KEEP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].apiId").value(1));
    }

    @Test
    void candidates_sendsEachPlayerOnceWithBothRankings() throws Exception {
        when(footballApi.fixtureSquads(555L)).thenReturn(Optional.of(List.of(
                candidate(1L, "Keeper", "Goalkeeper", 1, 0, 0),
                candidate(2L, "Defender", "Defender", 4, 0, 0),
                candidate(3L, "Striker", "Attacker", 9, 5, 2),
                candidate(4L, "Playmaker", "Midfielder", 8, 1, 6)
        )));

        mockMvc.perform(get("/api/fixtures/555/candidates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.players.length()").value(4))
                .andExpect(jsonPath("$.players[0].apiId").value(3))
                .andExpect(jsonPath("$.players[0].teamApiId").exists())
                .andExpect(jsonPath("$.scorerOrder[0]").value(3))
                .andExpect(jsonPath("$.scorerOrder[1]").value(4))
                .andExpect(jsonPath("$.scorerOrder[2]").value(2))
                .andExpect(jsonPath("$.scorerOrder[3]").value(1))
                .andExpect(jsonPath("$.assistOrder[0]").value(4))
                .andExpect(jsonPath("$.assistOrder[1]").value(3))
                .andExpect(jsonPath("$.assistOrder[2]").value(2))
                .andExpect(jsonPath("$.assistOrder[3]").value(1));
    }

    @Test
    void candidates_playerWithoutPosition_ranksAfterKnownPositions() throws Exception {
        when(footballApi.fixtureSquads(555L)).thenReturn(Optional.of(List.of(
                candidate(5L, "Newcomer", null, null, 0, 0),
                candidate(1L, "Keeper", "Goalkeeper", 1, 0, 0)
        )));

        mockMvc.perform(get("/api/fixtures/555/candidates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.scorerOrder[0]").value(1))
                .andExpect(jsonPath("$.scorerOrder[1]").value(5))
                .andExpect(jsonPath("$.assistOrder[0]").value(1))
                .andExpect(jsonPath("$.assistOrder[1]").value(5));
    }

    @Test
    void candidates_unknownFixture_returnsNotFound() throws Exception {

        mockMvc.perform(get("/api/fixtures/999/candidates"))
                .andExpect(status().isNotFound());
    }

    @Test
    void players_unknownFixture_returnsNotFound() throws Exception {

        mockMvc.perform(get("/api/fixtures/999/players"))
                .andExpect(status().isNotFound());
    }

    @Test
    void lineups_returnsSquadsWithSeasonNumbers() throws Exception {
        when(footballApi.fixtureLineups(555L)).thenReturn(Optional.of(new FixtureLineups(
                555L,
                KICKOFF.minusHours(1),
                true,
                new FixtureLineups.TeamLineup(
                        new TeamInfo(10L, "Home", "HOM", "homeLogo", null),
                        "4-3-3",
                        new FixtureLineups.Kit(
                                new FixtureLineups.KitColors("#A50044", "#FFFFFF", "#004D98"),
                                new FixtureLineups.KitColors("#1A1A1A", "#FFFFFF", "#1A1A1A")),
                        new FixtureLineups.Coach(5001L, "Hansi Flick", "coach.png"),
                        List.of(new FixtureLineups.LineupPlayer(7002L, "Lewandowski", "https://img.test/7002.png", 9, "F", "4:2", 26, 3, 0),
                                new FixtureLineups.LineupPlayer(7004L, "Szczesny", null, 1, "G", "1:1", 0, 0, 12)),
                        List.of(new FixtureLineups.LineupPlayer(7003L, "Torres", null, 11, "F", null, 10, 1, 0))),
                new FixtureLineups.TeamLineup(
                        new TeamInfo(20L, "Away", "AWY", "awayLogo", null),
                        null, null, null, List.of(), List.of()))));

        mockMvc.perform(get("/api/fixtures/555/lineups"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true))
                .andExpect(jsonPath("$.availableFrom").value("2026-07-06T17:00:00Z"))
                .andExpect(jsonPath("$.home.formation").value("4-3-3"))
                .andExpect(jsonPath("$.home.coach.name").value("Hansi Flick"))
                .andExpect(jsonPath("$.home.kit.outfield.shirt").value("#A50044"))
                .andExpect(jsonPath("$.home.kit.goalkeeper.number").value("#FFFFFF"))
                .andExpect(jsonPath("$.away.kit").doesNotExist())
                .andExpect(jsonPath("$.home.startingXi[0].photo").value("https://img.test/7002.png"))
                .andExpect(jsonPath("$.home.startingXi[0].seasonGoals").value(26))
                .andExpect(jsonPath("$.home.substitutes[0].name").value("Torres"))
                .andExpect(jsonPath("$.away.startingXi").isEmpty());
    }

    @Test
    void lineups_unknownFixture_returnsNotFound() throws Exception {
        when(footballApi.fixtureLineups(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/fixtures/999/lineups"))
                .andExpect(status().isNotFound());
    }

    @Test
    void events_returnsTimelineAsReturnedByTheApi() throws Exception {
        when(footballApi.fixtureEvents(555L)).thenReturn(Optional.of(List.of(
                new FixtureEventInfo(12, null, 10L, 7001L, "Scorer", 7002L, "Assister", "Goal", "Normal Goal",
                        MatchPeriod.FIRST_HALF),
                new FixtureEventInfo(45, 2, 20L, 7003L, "Booked", null, null, "Card", "Yellow Card",
                        MatchPeriod.FIRST_HALF)
        )));

        mockMvc.perform(get("/api/fixtures/555/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].minute").value(12))
                .andExpect(jsonPath("$[0].playerName").value("Scorer"))
                .andExpect(jsonPath("$[0].assistName").value("Assister"))
                .andExpect(jsonPath("$[1].extraMinute").value(2))
                .andExpect(jsonPath("$[1].type").value("Card"))
                .andExpect(jsonPath("$[1].detail").value("Yellow Card"));
    }

    @Test
    void events_unknownFixture_returnsNotFound() throws Exception {

        mockMvc.perform(get("/api/fixtures/999/events"))
                .andExpect(status().isNotFound());
    }

    private static FixtureInfo fixtureInfo(long id) {
        return new FixtureInfo(
                id,
                1001L,
                2026,
                KICKOFF,
                KICKOFF.toLocalDate(),
                FixtureStatus.UPCOMING,
                null,
                new TeamInfo(10L, "Home", "HOM", "homeLogo", null),
                new TeamInfo(20L, "Away", "AWY", "awayLogo", null),
                null,
                null,
                "Regular Season - 12",
                null,
                null,
                false
        , null, null);
    }

    private static PlayerCandidate candidate(long id, String name, String position, Integer number, int goals, int assists) {
        return new PlayerCandidate(id, name, position, number, "photo" + id, 10L, goals, assists, 0, "26/27", null, null, null);
    }

    @Test
    void form_narrowsToACompetitionOfferedAsAChip() throws Exception {
        when(footballApi.fixtureForm(555L, null)).thenReturn(Optional.of(form(39L)));
        when(footballApi.fixtureForm(555L, 39L)).thenReturn(Optional.of(form(39L)));

        mockMvc.perform(get("/api/fixtures/555/form").param("competition", "39"))
                .andExpect(status().isOk());

        verify(footballApi).fixtureForm(555L, 39L);
    }

    @Test
    void form_ignoresACompetitionThatIsNotAChipSoItNeverReachesTheCache() throws Exception {
        when(footballApi.fixtureForm(555L, null)).thenReturn(Optional.of(form(39L)));

        mockMvc.perform(get("/api/fixtures/555/form").param("competition", "123456789"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableCompetitions[0].apiId").value(39));

        verify(footballApi, never()).fixtureForm(555L, 123456789L);
    }

    @Test
    void form_unknownFixtureIs404() throws Exception {
        when(footballApi.fixtureForm(999L, null)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/fixtures/999/form").param("competition", "39"))
                .andExpect(status().isNotFound());
    }

    private static FixtureForm form(long competitionApiId) {
        return new FixtureForm(555L, null, null, null, null,
                List.of(new FixtureForm.CompetitionRef(competitionApiId, "Premier League")));
    }
}
