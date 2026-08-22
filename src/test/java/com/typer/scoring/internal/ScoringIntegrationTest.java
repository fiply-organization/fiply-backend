package com.typer.scoring.internal;

import com.typer.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import(TestcontainersConfiguration.class)
@Sql("/db/scoring-e2e-seed.sql")
class ScoringIntegrationTest {

    @Autowired
    ScoringService scoringService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void rescore_scoresPredictionsOfFinishedFixture() {
        scoringService.rescore(980001L);

        Integer total = jdbcTemplate.queryForObject(
                "select coalesce(sum(global_points), 0) from user_predictions where fixture_api_id = 980001",
                Integer.class);
        assertThat(total).isEqualTo(4);
        assertThat(betColumn("EXACT_SCORE", "result")).isEqualTo("WON");
        assertThat(betColumn("EXACT_SCORE", "outcome")).isEqualTo("EXACT_HIT");
        assertThat(betColumn("SCORER", "result")).isEqualTo("WON");
        assertThat(betColumn("SCORER", "outcome")).isEqualTo("HIT");
    }

    private String betColumn(String type, String column) {
        return jdbcTemplate.queryForObject(
                "select " + column + " from user_predictions where fixture_api_id = 980001 and bet_type = ?",
                String.class, type);
    }
}
