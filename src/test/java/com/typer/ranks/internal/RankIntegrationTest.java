package com.typer.ranks.internal;

import com.typer.IntegrationTest;
import com.typer.ranks.RankTier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/rank-seed.sql")
class RankIntegrationTest {

    private static final Instant NOW = Instant.parse("2026-09-29T10:00:00Z");
    private static final UUID PLAYER = UUID.fromString("a7e00000-0000-0000-0000-000000000001");
    private static final UUID MATE = UUID.fromString("a7e00000-0000-0000-0000-000000000002");
    private static final UUID STRANGER = UUID.fromString("a7e00000-0000-0000-0000-000000000003");
    private static final long LEAGUE = 977001L;
    private static final String AUTUMN = "2026-AUTUMN";
    private static final String SPRING = "2026-SPRING";

    @TestConfiguration
    static class FixedClock {

        @Bean
        @Primary
        Clock rankTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    RankService rankService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void seedBets() {
        OffsetDateTime firstKickoff = OffsetDateTime.of(2026, 9, 1, 18, 0, 0, 0, ZoneOffset.UTC);
        for (int n = 1; n <= 20; n++) {
            boolean hit = n % 3 == 0;
            OffsetDateTime kickoff = firstKickoff.plusDays(n - 1L);
            matchBet(977000 + n, hit ? "WON" : "LOST", hit ? "EXACT_HIT" : "MISS", hit ? 4 : 0, 4, kickoff);
        }
        matchBet(977901, "VOID", "VOID", 0, 0, firstKickoff.plusDays(21));
        matchBet(977902, "WON", "EXACT_HIT", 4, 4, OffsetDateTime.of(2026, 7, 10, 18, 0, 0, 0, ZoneOffset.UTC));
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, league_api_id, season_year, market_type,
                                              predicted_team_api_id, result, outcome, global_points, max_points,
                                              settled_at, created_at, updated_at)
                values (?, ?, 'SEASON', ?, 2026, 'COMPETITION_WINNER', 1, 'WON', 'HIT', 30, 30, ?, now(), now())
                """, UUID.randomUUID(), PLAYER, LEAGUE, firstKickoff.plusDays(22));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_changes where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_days where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from player_rank_seasons where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_seasons where season_key = ?", SPRING);
    }

    private void matchBet(long fixtureApiId, String result, String outcome, int points, int max,
                          OffsetDateTime kickoff) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id,
                                              fixture_season_year, bet_type, predicted_home_goals,
                                              predicted_away_goals, result, outcome, global_points, max_points,
                                              settled_at, created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, ?, 2026, 'EXACT_SCORE', 1, 0, ?, ?, ?, ?, ?, now(), now(), ?)
                """, UUID.randomUUID(), PLAYER, fixtureApiId, LEAGUE, result, outcome, points, max,
                kickoff.plusHours(2), kickoff);
    }

    private void signedInAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private int count(String table) {
        Integer rows = jdbcTemplate.queryForObject("select count(*) from " + table + " where user_id = ?",
                Integer.class, PLAYER);
        return rows == null ? 0 : rows;
    }

    @Test
    void theRankCountsOnlySettledMatchBetsKickedOffInTheSeason() {
        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);

        RankView rank = rankService.myRank("football");

        assertThat(rank.settledPredictions())
                .as("void, July and season-market bets stay out")
                .isEqualTo(20);
        assertThat(rank.tier().isRanked()).isTrue();
        assertThat(rank.accuracy()).isEqualTo(24.0 / 80);
        assertThat(rank.rating()).isEqualTo(rank.progress().current());
        assertThat(rank.progress().target()).isEqualTo(100);
        assertThat(rank.season().key()).isEqualTo(AUTUMN);
        assertThat(rank.season().running()).isTrue();
        assertThat(rank.nextSeasonStartsOn()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(rankService.myHistory("football")).last()
                .satisfies(entry -> assertThat(entry.direction()).isEqualTo(RankDirection.FIRST));
    }

    @Test
    void theFormChartShowsTheLastSevenDaysEndingToday() {
        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);

        List<RankFormDay> form = rankService.myForm("football");

        assertThat(form).hasSize(7);
        assertThat(form.getLast().date()).isEqualTo(LocalDate.of(2026, 9, 29));
        assertThat(form.getLast().tier()).isEqualTo(rankService.myRank("football").tier());
        assertThat(form).allSatisfy(day -> assertThat(day.progress()).isNotNull());
    }

    @Test
    void recalculatingAgainChangesNothing() {
        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);
        RankView first = rankService.myRank("football");
        int changes = count("rank_changes");
        int days = count("rank_days");

        rankService.recalculate(PLAYER);

        assertThat(rankService.myRank("football")).isEqualTo(first);
        assertThat(count("rank_changes")).isEqualTo(changes);
        assertThat(count("rank_days")).isEqualTo(days);
    }

    @Test
    void aGroupMateSeesTheRankAndAStrangerDoesNot() {
        rankService.recalculate(PLAYER);

        signedInAs(MATE);
        assertThat(rankService.rankOf(PLAYER, "football").settledPredictions()).isEqualTo(20);
        assertThat(rankService.historyOf(PLAYER, "football")).isNotEmpty();

        signedInAs(STRANGER);
        assertThatThrownBy(() -> rankService.rankOf(PLAYER, "football"))
                .isInstanceOf(RankNotVisibleException.class);
        assertThatThrownBy(() -> rankService.formOf(PLAYER, "football"))
                .isInstanceOf(RankNotVisibleException.class);
    }

    @Test
    void anUnknownSportIsRejected() {
        signedInAs(PLAYER);

        assertThatThrownBy(() -> rankService.myRank("tennis")).isInstanceOf(UnknownRankSportException.class);
    }

    @Test
    void aSeasonPastItsGraceIsFrozenAndListedWithTheTierItEndedOn() {
        jdbcTemplate.update("""
                insert into rank_seasons (sport, season_key, starts_on, ends_on)
                values ('FOOTBALL', ?, '2026-01-01', '2026-07-01')
                on conflict (sport, season_key) do nothing
                """, SPRING);
        jdbcTemplate.update("""
                insert into player_rank_seasons (user_id, sport, season_key, settled_count, tier, tier_index, bar,
                                                 shield_left, bets_since_placement, accuracy, form_z, peak_tier,
                                                 changed_at, last_settled_at, last_bet_id, updated_at)
                values (?, 'FOOTBALL', ?, 40, 'SILVER_3', 7, 42.5, 0, 25, 0.28, -1.0, 'SILVER_4',
                        '2026-06-01T20:00:00Z', '2026-06-20T20:00:00Z', null, now())
                """, PLAYER, SPRING);
        signedInAs(PLAYER);
        assertThat(rankService.mySeasons("football")).as("not frozen yet").isEmpty();

        assertThat(rankService.freezeFinishedSeasons()).isGreaterThanOrEqualTo(1);

        assertThat(rankService.mySeasons("football")).singleElement().satisfies(result -> {
            assertThat(result.season().key()).isEqualTo(SPRING);
            assertThat(result.season().endsOn()).isEqualTo(LocalDate.of(2026, 6, 30));
            assertThat(result.tier()).isEqualTo(RankTier.SILVER_3);
            assertThat(result.peakTier()).isEqualTo(RankTier.SILVER_4);
        });
    }
}
