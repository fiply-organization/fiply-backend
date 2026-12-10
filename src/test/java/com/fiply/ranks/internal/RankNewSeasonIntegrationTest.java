package com.fiply.ranks.internal;

import com.fiply.IntegrationTest;
import com.fiply.ranks.RankTier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
@Sql("/db/rank-seed.sql")
class RankNewSeasonIntegrationTest {

    private static final Instant NOW = Instant.parse("2027-01-03T10:00:00Z");
    private static final UUID PLAYER = UUID.fromString("a7e00000-0000-0000-0000-000000000005");
    private static final long LEAGUE = 977002L;

    @TestConfiguration
    static class FixedClock {

        @Bean
        @Primary
        Clock rankNewSeasonTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    RankService rankService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_changes where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_days where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from player_rank_seasons where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_seasons where season_key = '2027-SPRING'");
    }

    private void matchBet(long fixtureApiId, int points, OffsetDateTime kickoff) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id,
                                              fixture_season_year, bet_type, predicted_home_goals,
                                              predicted_away_goals, result, outcome, global_points, max_points,
                                              settled_at, created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, ?, 2026, 'EXACT_SCORE', 1, 0, ?, ?, ?, 4, ?, now(), now(), ?)
                """, UUID.randomUUID(), PLAYER, fixtureApiId, LEAGUE, points > 0 ? "WON" : "LOST",
                points > 0 ? "EXACT_HIT" : "MISS", points, kickoff.plusHours(2), kickoff);
    }

    private String tierIn(String seasonKey) {
        return jdbcTemplate.queryForObject("select tier from player_rank_seasons where user_id = ? and season_key = ?",
                String.class, PLAYER, seasonKey);
    }

    @Test
    void actOneOfANewSeasonStartsFromScratchEvenForARankedPlayer() {
        OffsetDateTime autumn = OffsetDateTime.of(2026, 10, 1, 18, 0, 0, 0, ZoneOffset.UTC);
        for (int n = 0; n < 20; n++) {
            matchBet(978000 + n, 4, autumn.plusDays(n));
        }
        matchBet(978100, 4, OffsetDateTime.of(2027, 1, 2, 12, 0, 0, 0, ZoneOffset.UTC));

        rankService.recalculate(PLAYER);

        assertThat(tierIn("2026-AUTUMN")).as("still open in its grace days, so replayed too").isNotEqualTo("UNRANKED");
        assertThat(tierIn("2027-SPRING"))
                .as("a hard reset: no rank carried over from 2026, the first rank comes after 15 bets again")
                .isEqualTo(RankTier.UNRANKED.name());
    }
}
