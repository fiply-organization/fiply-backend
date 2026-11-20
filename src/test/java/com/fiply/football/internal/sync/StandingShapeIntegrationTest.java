package com.fiply.football.internal.sync;

import com.fiply.IntegrationTest;
import com.fiply.football.CompetitionInfo;
import com.fiply.football.FootballApi;
import com.fiply.football.internal.client.dto.common.TeamRef;
import com.fiply.football.internal.client.dto.standing.StandingsResponseDto;
import com.fiply.football.internal.domain.Season;
import com.fiply.football.internal.domain.SeasonRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/season-markets-seed.sql")
class StandingShapeIntegrationTest {

    private static final long LEAGUE = 910001L;
    private static final long CHAMPION = 910001L;
    private static final long DOOMED = 910002L;

    @Autowired
    StandingSyncWriter writer;

    @Autowired
    SeasonRepository seasonRepository;

    @Autowired
    FootballApi footballApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    CacheManager cacheManager;

    @AfterEach
    void restoreSeededTable() {
        jdbcTemplate.update("update standings set group_label = 'Season League' where season_id = 910001");
        jdbcTemplate.update("update standings set zone = 'RELEGATION' where season_id = 910001 and team_id = 910002");
        jdbcTemplate.update("update standings set zone = 'NONE' where season_id = 910001 and team_id = 910001");
    }

    private static StandingsResponseDto.Standing row(long teamApiId, int rank, String group, String description) {
        return new StandingsResponseDto.Standing(
                rank, new TeamRef(teamApiId, "Team " + teamApiId, null), 30 - rank, 0, group, "WWDLW",
                description,
                new StandingsResponseDto.Standing.Stats(10, 5, 2, 3,
                        new StandingsResponseDto.Standing.Stats.Goals(15, 12)));
    }

    private CompetitionInfo competition() {
        cacheManager.getCache("catalog-competitions").clear();
        return footballApi.competitions().stream()
                .filter(competition -> competition.apiId() == LEAGUE)
                .findFirst()
                .orElseThrow();
    }

    private Season currentSeason() {
        return seasonRepository.findByLeague_ApiIdAndCurrentTrue(LEAGUE).orElseThrow();
    }

    @Test
    void aPlainLeagueTableComesBackFromTheSyncAsOneTable() {
        writer.upsertStandings(currentSeason(), List.of(
                row(CHAMPION, 1, "Season League", null),
                row(DOOMED, 2, "Season League", "Relegation")));

        assertThat(jdbcTemplate.queryForObject(
                "select group_label from standings where season_id = 910001 and team_id = 910001", String.class))
                .as("the provider labels every table it publishes, a plain league's included, and the sync "
                        + "stores that label as it arrives")
                .isEqualTo("Season League");
        assertThat(footballApi.currentSeason(LEAGUE).orElseThrow().singleTable())
                .as("one label is still one table; treating a label as proof of groups made every league "
                        + "look like a cup and silently withdrew its winner and relegation markets")
                .isTrue();
        assertThat(footballApi.currentSeason(LEAGUE).orElseThrow().relegationZone()).isTrue();
        assertThat(competition().singleTable()).isTrue();
    }

    @Test
    void aGroupStageTableComesBackFromTheSyncAsSeveralTables() {
        writer.upsertStandings(currentSeason(), List.of(
                row(CHAMPION, 1, "Group A", null),
                row(DOOMED, 1, "Group B", null)));

        assertThat(footballApi.currentSeason(LEAGUE).orElseThrow().singleTable()).isFalse();
        assertThat(footballApi.currentSeason(LEAGUE).orElseThrow().relegationZone()).isFalse();
        assertThat(competition().singleTable())
                .as("the competition tab reads this to show groups instead of one table")
                .isFalse();
    }
}
