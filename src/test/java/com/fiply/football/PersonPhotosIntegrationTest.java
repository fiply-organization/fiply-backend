package com.fiply.football;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class PersonPhotosIntegrationTest {

    private static final long FIXTURE = 987001L;

    @Autowired
    WebApplicationContext context;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    CacheManager cacheManager;

    MockMvc mockMvc;

    @BeforeEach
    void seed() {
        cacheManager.getCache("catalog-fixture-lineups").evict(FIXTURE);
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (987001, 987001, 'Photo League', 'League', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current)
                overriding system value values (987001, 987001, 2026, date '2026-08-01', date '2027-05-31', true)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into teams (id, api_id, name, code, logo)
                overriding system value values (987001, 987001, 'Mike FC', 'MIK', 'https://media.example/teams/987001.png'),
                                               (987002, 987002, 'Oscar FC', 'OSC', null)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into players (id, api_id, name, position, shirt_number, photo, team_id)
                overriding system value values
                    (987001, 987001, 'R. Striker', 'Attacker', 9, 'https://media.example/players/987001.png', 987001)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into squad_members (team_id, player_id, shirt_number) values (987001, 987001, 9)
                on conflict do nothing
                """);
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                                      round, created_at, updated_at)
                overriding system value values (?, ?, 987001, 987001, 987002, now() + interval '30 minutes', 'NS',
                                                'UPCOMING', 'Regular Season - 1', now(), now())
                on conflict (id) do nothing
                """, FIXTURE, FIXTURE);
        jdbcTemplate.update("""
                insert into fixture_lineups (fixture_id, team_id, formation, coach_api_id, coach_name, coach_photo,
                                             updated_at)
                values (?, 987001, '4-3-3', 987001, 'C. Coach', 'https://media.example/coachs/987001.png', now())
                on conflict do nothing
                """, FIXTURE);
        jdbcTemplate.update("""
                insert into fixture_lineup_players (lineup_id, player_api_id, player_name, shirt_number, position,
                                                    grid, starter)
                select id, 987001, 'R. Striker', 9, 'F', '4:1', true from fixture_lineups where fixture_id = ?
                on conflict do nothing
                """, FIXTURE);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                delete from fixture_lineup_players
                where lineup_id in (select id from fixture_lineups where fixture_id = ?)
                """, FIXTURE);
        jdbcTemplate.update("delete from fixture_lineups where fixture_id = ?", FIXTURE);
        jdbcTemplate.update("delete from fixtures where id = ?", FIXTURE);
        jdbcTemplate.update("delete from squad_members where player_id = 987001");
        jdbcTemplate.update("delete from players where id = 987001");
        jdbcTemplate.update("delete from seasons where id = 987001");
        jdbcTemplate.update("delete from leagues where id = 987001");
        jdbcTemplate.update("delete from teams where id in (987001, 987002)");
    }

    @Test
    void lineUpsCarryNoPhotoOfAPlayerOrCoachThoughBothAreStoredWhileTheCrestStays() throws Exception {
        mockMvc.perform(get("/api/fixtures/{id}/lineups", FIXTURE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.home.coach.name").value("C. Coach"))
                .andExpect(jsonPath("$.home.coach.photo").value(nullValue()))
                .andExpect(jsonPath("$.home.startingXi[0].name").value("R. Striker"))
                .andExpect(jsonPath("$.home.startingXi[0].shirtNumber").value(9))
                .andExpect(jsonPath("$.home.startingXi[0].photo").value(nullValue()))
                .andExpect(jsonPath("$.home.team.logo").value("https://media.example/teams/987001.png"));
    }
}
