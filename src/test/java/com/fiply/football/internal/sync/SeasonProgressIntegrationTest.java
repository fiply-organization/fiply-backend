package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class SeasonProgressIntegrationTest {

    private static final long LEAGUE = 967001L;

    @Autowired
    SeasonProgress seasonProgress;

    @Autowired
    SeasonRepository seasonRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seed() {
        jdbcTemplate.update("""
                insert into leagues (id, api_id, name, type, country_name)
                overriding system value values (967001, 967001, 'Knockout Cup', 'Cup', 'Testland')
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into seasons (id, league_id, year, start_date, end_date, current)
                overriding system value values (967001, 967001, 2025, date '2025-06-01', date '2025-07-01', true)
                on conflict (id) do nothing
                """);
        jdbcTemplate.update("""
                insert into teams (id, api_id, name, code)
                overriding system value values (967001, 967001, 'Oscar FC', 'OSC'), (967002, 967002, 'Papa FC', 'PAP'),
                                               (967003, 967003, 'Quebec FC', 'QUE')
                on conflict (id) do nothing
                """);
        fixture(967001, 967001, 967002, "FT", "FINISHED");
        fixture(967002, 967002, 967003, "PST", "POSTPONED");
    }

    private void fixture(long id, long home, long away, String apiStatus, String status) {
        jdbcTemplate.update("""
                insert into fixtures (id, api_id, season_id, home_team_id, away_team_id, kickoff_at, api_status, status,
                                      round, created_at, updated_at)
                overriding system value values (?, ?, 967001, ?, ?, timestamptz '2025-06-20 19:00:00+00', ?, ?,
                                                'Final', now(), now())
                on conflict (id) do nothing
                """, id, id, home, away, apiStatus, status);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from fixtures where season_id = 967001");
        jdbcTemplate.update("delete from seasons where id = 967001");
        jdbcTemplate.update("delete from leagues where id = 967001");
        jdbcTemplate.update("delete from teams where id in (967001, 967002, 967003)");
    }

    private Season season() {
        return seasonRepository.findByLeague_ApiIdAndYear(LEAGUE, 2025).orElseThrow();
    }

    @Test
    void onlyTheTeamsOfAMatchStillToBePlayedCountAsStillPlaying() {
        assertThat(seasonProgress.teamsStillToPlay(season())).containsExactlyInAnyOrder(967002L, 967003L);
    }

    @Test
    void aPostponedMatchKeepsASeasonPastItsEndDateOpen() {
        assertThat(seasonProgress.concluded(season())).isFalse();

        jdbcTemplate.update("update fixtures set api_status = 'FT', status = 'FINISHED' where id = 967002");

        assertThat(seasonProgress.concluded(season())).isTrue();
    }
}
