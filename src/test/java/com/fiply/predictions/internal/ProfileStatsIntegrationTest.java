package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.predictions.PlayerFormApi;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

@IntegrationTest
@Sql("/db/profile-stats-seed.sql")
class ProfileStatsIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("97e00000-0000-0000-0000-000000000001");
    private static final long STATS_LEAGUE = 970001L;
    private static final long STATS_CUP = 970002L;

    @Autowired
    ProfileStatsService profileStatsService;

    @Autowired
    PredictionQueryService predictionQueryService;

    @Autowired
    PlayerFormApi playerFormApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void signIn() {
        signInAs(PLAYER);
    }

    private void signInAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void statsCountAndScoreOnlyTheSettledBets() {
        ProfileStats stats = profileStatsService.stats();

        assertThat(stats.predictions()).as("five of the seven bets are settled; the VOID and the PENDING one are not")
                .isEqualTo(5);
        assertThat(stats.points()).isEqualTo(9);
        assertThat(stats.wonPredictions()).as("two match bets and the season market").isEqualTo(3);
        assertThat(stats.accuracy())
                .as("nine points out of the sixteen the five settled bets could bring; the VOID and the PENDING "
                        + "one are out of it")
                .isEqualTo(9.0 / 16, within(1e-9));
    }

    @Test
    void theLongestStreakCountsMatchesWithPointsAndStepsOverCancelledOnes() {
        UUID streaker = UUID.fromString("97e00000-0000-0000-0000-0000000000f1");
        OffsetDateTime first = OffsetDateTime.of(2026, 9, 1, 18, 0, 0, 0, ZoneOffset.UTC);
        try {
            matchBet(streaker, 970901, first, "SCORER", "WON", 2);
            matchBet(streaker, 970901, first, "EXACT_SCORE", "LOST", 0);
            matchBet(streaker, 970902, first.plusDays(1), "EXACT_SCORE", "LOST", 0);
            matchBet(streaker, 970903, first.plusDays(2), "EXACT_SCORE", "WON", 4);
            matchBet(streaker, 970904, first.plusDays(3), "EXACT_SCORE", "VOID", 0);
            matchBet(streaker, 970905, first.plusDays(4), "CARDS", "WON", 1);
            matchBet(streaker, 970906, first.plusDays(5), "EXACT_SCORE", "WON", 2);
            matchBet(streaker, 970907, first.plusDays(6), "EXACT_SCORE", "PENDING", 0);
            matchBet(streaker, 970908, first.plusDays(7), "EXACT_SCORE", "LOST", 0);

            signInAs(streaker);
            assertThat(profileStatsService.stats().longestPointsStreak())
                    .as("the third, fifth and sixth match: the cancelled fourth neither counts nor breaks the run, "
                            + "and the pending seventh is not settled")
                    .isEqualTo(3);
        } finally {
            jdbcTemplate.update("delete from user_predictions where user_id = ?", streaker);
        }
    }

    @Test
    void theSeasonStreakCountsOnlyMatchesThatKickedOffInsideTheWindow() {
        UUID streaker = UUID.fromString("97e00000-0000-0000-0000-0000000000f2");
        OffsetDateTime first = OffsetDateTime.of(2026, 12, 29, 18, 0, 0, 0, ZoneOffset.UTC);
        Instant springStart = OffsetDateTime.of(2026, 12, 31, 23, 0, 0, 0, ZoneOffset.UTC).toInstant();
        Instant springEnd = OffsetDateTime.of(2027, 6, 30, 22, 0, 0, 0, ZoneOffset.UTC).toInstant();
        try {
            matchBet(streaker, 970911, first, "EXACT_SCORE", "WON", 4);
            matchBet(streaker, 970912, first.plusDays(1), "EXACT_SCORE", "WON", 2);
            matchBet(streaker, 970913, first.plusDays(3), "EXACT_SCORE", "WON", 2);
            matchBet(streaker, 970914, first.plusDays(4), "EXACT_SCORE", "LOST", 0);
            matchBet(streaker, 970915, first.plusDays(5), "EXACT_SCORE", "WON", 1);

            assertThat(playerFormApi.longestPointsStreak(streaker, springStart, springEnd))
                    .as("only the third match of the autumn run kicked off in the spring window")
                    .isEqualTo(1);
            signInAs(streaker);
            assertThat(profileStatsService.stats().longestPointsStreak())
                    .as("the lifetime figure still runs across the season boundary")
                    .isEqualTo(3);
        } finally {
            jdbcTemplate.update("delete from user_predictions where user_id = ?", streaker);
        }
    }

    private void matchBet(UUID userId, long fixtureApiId, OffsetDateTime kickoff, String betType, String result,
                          int points) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id,
                                              fixture_season_year, bet_type, predicted_home_goals,
                                              predicted_away_goals, predicted_player_api_id, predicted_cards_bucket,
                                              result, global_points, max_points, settled_at, created_at,
                                              updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, ?, 2026, ?, 1, 0, 1, 'NONE', ?, ?, 4, ?, now(), now(), ?)
                """, UUID.randomUUID(), userId, fixtureApiId, STATS_LEAGUE, betType, result, points,
                "PENDING".equals(result) ? null : kickoff.plusHours(2), kickoff);
    }

    @Test
    void competitionAccuracyMergesMatchBetsWithSeasonMarkets() {
        List<CompetitionAccuracy> rows = profileStatsService.competitionAccuracy().stream()
                .filter(row -> row.competitionApiId() == STATS_LEAGUE || row.competitionApiId() == STATS_CUP)
                .toList();

        assertThat(rows).extracting(CompetitionAccuracy::competitionApiId)
                .as("the better competition comes first")
                .containsExactly(STATS_LEAGUE, STATS_CUP);

        CompetitionAccuracy league = rows.getFirst();
        assertThat(league.name()).isEqualTo("Stats League");
        assertThat(league.predictions())
                .as("three settled match bets plus one settled season market")
                .isEqualTo(4);
        assertThat(league.accuracy()).isEqualTo(0.75, within(1e-9));
        assertThat(league.points())
                .as("three and one from the match bets, five from the season market")
                .isEqualTo(9);
        assertThat(league.wonPredictions()).isEqualTo(3);

        CompetitionAccuracy cup = rows.get(1);
        assertThat(cup.predictions()).as("the pending bet does not count").isEqualTo(1);
        assertThat(cup.wonPredictions()).isZero();
        assertThat(cup.accuracy()).isZero();
    }

    @Test
    void historyWalksTheMatchesByKickoffNotByWhenTheBetWasPlaced() {
        PredictionHistory firstPage = predictionQueryService.history(null, null, null, 2, null);

        assertThat(firstPage.rows()).extracting(CompetitionFixture::fixtureId)
                .as("all three bets were placed in the same instant, so only kickoff can order them")
                .containsExactly(970201L, 970102L);
        assertThat(firstPage.nextCursor()).isNotNull();

        PredictionHistory secondPage = predictionQueryService.history(null, null, null, 2, firstPage.nextCursor());

        assertThat(secondPage.rows()).extracting(CompetitionFixture::fixtureId).containsExactly(970101L);
        assertThat(secondPage.nextCursor()).as("nothing older left").isNull();
        assertThat(secondPage.rows().getFirst().prediction().betsPlaced())
                .as("the card carries my own summary for that match")
                .isEqualTo(2);
    }

    @Test
    void historyNarrowedToOneCompetitionLeavesTheOthersOut() {
        PredictionHistory history = predictionQueryService.history(970001L, null, null, null, null);

        assertThat(history.rows()).extracting(CompetitionFixture::fixtureId)
                .containsExactly(970102L, 970101L);
        assertThat(history.total()).isEqualTo(2);
    }
}
