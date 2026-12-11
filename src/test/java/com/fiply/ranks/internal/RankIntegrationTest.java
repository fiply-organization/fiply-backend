package com.fiply.ranks.internal;

import com.fiply.IntegrationTest;
import com.fiply.leaderboard.internal.LadderAround;
import com.fiply.leaderboard.internal.LeaderboardScope;
import com.fiply.leaderboard.internal.RankLadder;
import com.fiply.leaderboard.internal.RankLadderQueryService;
import com.fiply.ranks.RankFamily;
import com.fiply.ranks.RankTier;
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
    private static final UUID ROOKIE = UUID.fromString("a7e00000-0000-0000-0000-000000000004");
    private static final UUID NEWBIE = UUID.fromString("a7e00000-0000-0000-0000-000000000005");
    private static final String SEEDED = "a7e00000-%";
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
    RankLadderQueryService ladderService;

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
        jdbcTemplate.update("update users set demo = false where id::text like ?", SEEDED);
        jdbcTemplate.update("update users set status = 'ACTIVE' where id = ?", PLAYER);
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_changes where user_id::text like ?", SEEDED);
        jdbcTemplate.update("delete from rank_days where user_id::text like ?", SEEDED);
        jdbcTemplate.update("delete from player_rank_seasons where user_id::text like ?", SEEDED);
        jdbcTemplate.update("delete from friendships where inviter_id::text like ?", SEEDED);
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
        assertThat(rank.windowPoints()).as("the points behind the accuracy").isEqualTo(24);
        assertThat(rank.wonPredictions()).isEqualTo(6);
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

        List<RankFormDay> form = rankService.myForm("football", 7);

        assertThat(form).hasSize(7);
        assertThat(form.getLast().date()).isEqualTo(LocalDate.of(2026, 9, 29));
        assertThat(form.getLast().tier()).isEqualTo(rankService.myRank("football").tier());
        assertThat(form).allSatisfy(day -> assertThat(day.progress()).isNotNull());
        assertThat(form).allSatisfy(day -> assertThat(day.seasonKey()).isEqualTo(AUTUMN));
    }

    @Test
    void aLongerFormChartReachesIntoThePreviousSeasonWhereThePlayerStoodThen() {
        rankService.recalculate(PLAYER);
        jdbcTemplate.update("""
                insert into rank_days (user_id, sport, season_key, day, tier, tier_index, bar, settled_count, accuracy)
                values (?, 'FOOTBALL', ?, '2026-06-20', 'SILVER_3', 7, 42.5, 40, 0.28)
                """, PLAYER, SPRING);
        signedInAs(PLAYER);

        List<RankFormDay> form = rankService.myForm("football", 100);

        assertThat(form).hasSize(100);
        assertThat(form.getFirst().date()).isEqualTo(LocalDate.of(2026, 6, 22));
        assertThat(form.getFirst().seasonKey()).isEqualTo(SPRING);
        assertThat(form.getFirst().tier()).as("the last spring day before the chart starts").isEqualTo(RankTier.SILVER_3);
        assertThat(form).filteredOn(day -> day.date().equals(LocalDate.of(2026, 8, 1))).singleElement()
                .satisfies(day -> {
                    assertThat(day.seasonKey()).isEqualTo(AUTUMN);
                    assertThat(day.tier()).as("the autumn starts from scratch").isEqualTo(RankTier.UNRANKED);
                });
        assertThat(form.getLast().tier()).isEqualTo(rankService.myRank("football").tier());
    }

    @Test
    void theWonBetsCountTheWholeSeasonNotJustTheWindow() {
        OffsetDateTime august = OffsetDateTime.of(2026, 8, 1, 18, 0, 0, 0, ZoneOffset.UTC);
        for (int n = 0; n < 40; n++) {
            OffsetDateTime kickoff = august.plusHours(18L * n);
            if (n < 10) {
                matchBet(976000 + n, "WON", "EXACT_HIT", 4, 4, kickoff);
            } else if (n == 10) {
                matchBet(976000 + n, "WON", "WINNER_HIT", 2, 4, kickoff);
            } else {
                matchBet(976000 + n, "LOST", "MISS", 0, 4, kickoff);
            }
        }
        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);

        RankView rank = rankService.myRank("football");

        assertThat(rank.settledPredictions()).isEqualTo(60);
        assertThat(rank.accuracy()).as("the latest 50 only").isEqualTo(26.0 / 200);
        assertThat(rank.wonPredictions())
                .as("all 60, the ten early exact hits and a winner-only hit on the score included")
                .isEqualTo(17);
    }

    @Test
    void theWonBetsAreThereBeforeTheFirstRank() {
        jdbcTemplate.update("delete from user_predictions where user_id = ? and fixture_api_id between ? and ?",
                PLAYER, 977011, 977020);
        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);

        RankView rank = rankService.myRank("football");

        assertThat(rank.tier()).isEqualTo(RankTier.UNRANKED);
        assertThat(rank.wonPredictions()).isEqualTo(3);
    }

    @Test
    void aPlayerWithoutASettledBetHasNoWonBets() {
        signedInAs(STRANGER);

        RankView rank = rankService.myRank("football");

        assertThat(rank.wonPredictions()).isZero();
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

    private List<Long> ids(String table) {
        return jdbcTemplate.queryForList("select id from " + table + " where user_id = ? order by id", Long.class,
                PLAYER);
    }

    private List<String> dayRows() {
        return jdbcTemplate.queryForList("""
                select concat_ws('|', day, tier, tier_index, bar, settled_count, accuracy)
                from rank_days where user_id = ? order by day
                """, String.class, PLAYER);
    }

    private List<String> changeRows() {
        return jdbcTemplate.queryForList("""
                select concat_ws('|', previous_tier, tier, bar, bet_id, changed_at)
                from rank_changes where user_id = ? order by changed_at, bet_id
                """, String.class, PLAYER);
    }

    @Test
    void recalculatingAgainRewritesNoRow() {
        rankService.recalculate(PLAYER);
        List<Long> days = ids("rank_days");
        List<Long> changes = ids("rank_changes");

        rankService.recalculate(PLAYER);

        assertThat(ids("rank_days")).as("an unchanged day is left in place, not deleted and inserted again")
                .isEqualTo(days);
        assertThat(ids("rank_changes")).isEqualTo(changes);
    }

    @Test
    void aCorrectedResultLeavesExactlyWhatARebuildFromScratchWould() {
        rankService.recalculate(PLAYER);
        jdbcTemplate.update("""
                update user_predictions set result = 'WON', outcome = 'EXACT_HIT', global_points = 4
                where user_id = ? and fixture_api_id = ?
                """, PLAYER, 977002L);
        rankService.recalculate(PLAYER);
        List<String> days = dayRows();
        List<String> changes = changeRows();

        jdbcTemplate.update("delete from rank_days where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from rank_changes where user_id = ?", PLAYER);
        rankService.recalculate(PLAYER);

        assertThat(days).isNotEmpty().isEqualTo(dayRows());
        assertThat(changes).isNotEmpty().isEqualTo(changeRows());
    }

    @Test
    void anyPlayerSeesTheRankSoItOpensFromTheGlobalRankingButAMissingAccountDoesNot() {
        rankService.recalculate(PLAYER);

        signedInAs(MATE);
        assertThat(rankService.rankOf(PLAYER, "football").settledPredictions()).isEqualTo(20);
        assertThat(rankService.historyOf(PLAYER, "football")).isNotEmpty();

        signedInAs(STRANGER);
        assertThat(rankService.rankOf(PLAYER, "football").settledPredictions())
                .as("the global ranking lists everybody, so a rank opened from it cannot be a 404")
                .isEqualTo(20);

        UUID nobody = UUID.fromString("a7e00000-0000-0000-0000-0000000000ff");
        assertThatThrownBy(() -> rankService.rankOf(nobody, "football"))
                .isInstanceOf(RankNotVisibleException.class);
        assertThatThrownBy(() -> rankService.formOf(nobody, "football", 7))
                .isInstanceOf(RankNotVisibleException.class);
    }

    @Test
    void aBetSettledAfterTheAccountWasDeletedDoesNotBringTheRankBack() {
        rankService.recalculate(PLAYER);
        jdbcTemplate.update("update users set status = 'DELETED' where id = ?", PLAYER);
        rankService.forget(PLAYER);

        rankService.recalculate(PLAYER);

        assertThat(count("player_rank_seasons")).isZero();
        assertThat(count("rank_changes")).isZero();
        assertThat(count("rank_days")).isZero();
        signedInAs(MATE);
        assertThat(ladderService.ladder("football", LeaderboardScope.GLOBAL, null, null, null, null).rows())
                .noneMatch(row -> row.userId().equals(PLAYER));
    }

    @Test
    void recalculatingADeletedAccountClearsWhatTheDeletionMissed() {
        rankService.recalculate(PLAYER);
        jdbcTemplate.update("update users set status = 'DELETED' where id = ?", PLAYER);

        rankService.recalculate(PLAYER);

        assertThat(count("player_rank_seasons")).isZero();
        assertThat(count("rank_changes")).isZero();
        assertThat(count("rank_days")).isZero();
    }

    @Test
    void anUnknownSportIsRejected() {
        signedInAs(PLAYER);

        assertThatThrownBy(() -> rankService.myRank("tennis")).isInstanceOf(UnknownRankSportException.class);
    }

    @Test
    void aPlayerRankedInActOneStartsActTwoTwoDivisionsLowerWithoutWaitingForFifteenBets() {
        jdbcTemplate.update("""
                insert into player_rank_seasons (user_id, sport, season_key, settled_count, tier, tier_index, bar,
                                                 shield_left, bets_since_placement, accuracy, form_z, peak_tier,
                                                 changed_at, last_settled_at, last_bet_id, updated_at)
                values (?, 'FOOTBALL', ?, 300, 'MASTER', ?, 80.0, 0, 285, 0.40, 12.0, 'MASTER',
                        '2026-06-01T20:00:00Z', '2026-06-20T20:00:00Z', null, now())
                """, PLAYER, SPRING, RankEngine.indexOf(RankTier.MASTER));
        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);

        assertThat(rankService.myHistory("football")).last().satisfies(first -> {
            assertThat(first.direction()).isEqualTo(RankDirection.FIRST);
            assertThat(first.tier()).as("above the Gold 5 cap of a first placement")
                    .isEqualTo(RankEngine.tierOf(RankEngine.indexOf(RankTier.MASTER) - 2));
        });
    }

    @Test
    void aPlayerRankedInActOneWaitsForOneBetNotFifteenBeforeActTwoShowsTheirRank() {
        jdbcTemplate.update("""
                insert into player_rank_seasons (user_id, sport, season_key, settled_count, tier, tier_index, bar,
                                                 shield_left, bets_since_placement, accuracy, updated_at)
                values (?, 'FOOTBALL', ?, 40, 'SILVER_3', 7, 42.5, 0, 25, 0.28, now())
                """, ROOKIE, SPRING);
        signedInAs(ROOKIE);

        RankView rank = rankService.myRank("football");

        assertThat(rank.tier()).isEqualTo(RankTier.UNRANKED);
        assertThat(rank.progress()).as("the first settled bet brings the act one rank back")
                .isEqualTo(new RankView.Progress(0, 1));
        assertThat(rank.firstRankThreshold()).isEqualTo(15);
        assertThat(rankService.myForm("football", 1)).singleElement()
                .satisfies(day -> assertThat(day.progress()).isEqualTo(new RankView.Progress(0, 1)));
        assertThat(ladderService.ladder("football", LeaderboardScope.GLOBAL, null, LadderAround.ME, null, null)
                .rows().getLast().progress()).isEqualTo(new RankLadder.Progress(0, 1));

        signedInAs(NEWBIE);
        assertThat(rankService.myRank("football").progress()).as("nothing to carry over")
                .isEqualTo(new RankView.Progress(0, 15));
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

    private void ladderRow(UUID userId, RankTier tier, int tierIndex, double bar, int settled, Double accuracy) {
        jdbcTemplate.update("""
                insert into player_rank_seasons (user_id, sport, season_key, settled_count, tier, tier_index, bar,
                                                 shield_left, bets_since_placement, accuracy, updated_at)
                values (?, 'FOOTBALL', ?, ?, ?, ?, ?, 0, 0, ?, now())
                """, userId, AUTUMN, settled, tier.name(), tierIndex, bar, accuracy);
    }

    private void yesterday(UUID userId, LocalDate day, RankTier tier, int tierIndex, double bar) {
        jdbcTemplate.update("""
                insert into rank_days (user_id, sport, season_key, day, tier, tier_index, bar, settled_count, accuracy)
                values (?, 'FOOTBALL', ?, ?, ?, ?, ?, 40, 0.3)
                """, userId, AUTUMN, day, tier.name(), tierIndex, bar);
    }

    private void friends(UUID inviter, UUID invitee) {
        jdbcTemplate.update("""
                insert into friendships (id, inviter_id, invitee_id, created_at, accepted_at)
                values (?, ?, ?, now(), now())
                """, UUID.randomUUID(), inviter, invitee);
    }

    private void aSmallLadder() {
        ladderRow(PLAYER, RankTier.GOLD_2, 11, 40.9, 60, 0.30);
        ladderRow(MATE, RankTier.GOLD_2, 11, 40.2, 70, 0.50);
        ladderRow(STRANGER, RankTier.SILVER_1, 5, 90.0, 30, 0.20);
        ladderRow(ROOKIE, RankTier.UNRANKED, -1, 0.0, 9, 0.25);
        LocalDate before = LocalDate.of(2026, 9, 28);
        yesterday(PLAYER, before, RankTier.GOLD_3, 12, 10.0);
        yesterday(PLAYER, LocalDate.of(2026, 9, 29), RankTier.GOLD_2, 11, 40.9);
        yesterday(MATE, before, RankTier.GOLD_2, 11, 60.0);
        yesterday(STRANGER, before, RankTier.SILVER_1, 5, 50.0);
        friends(PLAYER, MATE);
        friends(STRANGER, PLAYER);
        friends(PLAYER, ROOKIE);
        friends(NEWBIE, PLAYER);
    }

    @Test
    void theLadderGoesByTierThenByTheBarAsShownThenByAccuracy() {
        aSmallLadder();
        signedInAs(PLAYER);

        RankLadder ladder = ladderService.ladder("football", LeaderboardScope.FRIENDS, null, null, null, null);

        assertThat(ladder.seasonKey()).isEqualTo(AUTUMN);
        assertThat(ladder.total()).as("the newbie has no settled bet and is not the one asking").isEqualTo(4);
        assertThat(ladder.rows()).extracting(RankLadder.Row::userId)
                .as("both on a bar of 40 in Gold 2, so the higher accuracy goes first")
                .containsExactly(MATE, PLAYER, STRANGER, ROOKIE);
        assertThat(ladder.rows()).extracting(RankLadder.Row::position).containsExactly(1, 2, 3, 4);
        assertThat(ladder.rows()).extracting(RankLadder.Row::placeInTier).containsExactly(1, 2, 1, 1);
        assertThat(ladder.rows()).extracting(RankLadder.Row::previousPosition)
                .as("movement is no longer tracked")
                .containsOnlyNulls();
        RankLadder.Row me = ladder.rows().get(1);
        assertThat(me.me()).isTrue();
        assertThat(me.login()).isEqualTo("rankplayer");
        assertThat(me.progress()).isEqualTo(new RankLadder.Progress(40, 100));
        assertThat(ladder.rows().get(3).progress())
                .as("unranked rows count settled bets towards the first rank")
                .isEqualTo(new RankLadder.Progress(9, 15));
        assertThat(ladder.previousCursor()).isNull();
        assertThat(ladder.nextCursor()).isNull();
    }

    @Test
    void tiesFallToTheBarAsShownThenAccuracyWithNoneLastThenTheId() {
        ladderRow(PLAYER, RankTier.GOLD_2, 11, 40.9, 60, null);
        ladderRow(MATE, RankTier.GOLD_2, 11, 40.2, 70, 0.50);
        ladderRow(STRANGER, RankTier.GOLD_2, 11, 40.0, 30, 0.50);
        ladderRow(ROOKIE, RankTier.UNRANKED, -1, 0.0, 9, 0.90);
        ladderRow(NEWBIE, RankTier.UNRANKED, -1, 0.0, 12, 0.10);
        friends(PLAYER, MATE);
        friends(STRANGER, PLAYER);
        friends(PLAYER, ROOKIE);
        friends(NEWBIE, PLAYER);
        signedInAs(PLAYER);

        RankLadder ladder = ladderService.ladder("football", LeaderboardScope.FRIENDS, null, null, null, null);

        assertThat(ladder.total()).isEqualTo(5);
        assertThat(ladder.rows()).extracting(RankLadder.Row::userId)
                .containsExactly(MATE, STRANGER, PLAYER, NEWBIE, ROOKIE);
        assertThat(ladder.rows()).extracting(RankLadder.Row::position).containsExactly(1, 2, 3, 4, 5);
        assertThat(ladder.rows()).extracting(RankLadder.Row::placeInTier).containsExactly(1, 2, 3, 1, 2);

        RankLadder around = ladderService.ladder("football", LeaderboardScope.FRIENDS, null, LadderAround.ME, 1, null);
        assertThat(around.rows()).singleElement().satisfies(row -> {
            assertThat(row.userId()).isEqualTo(PLAYER);
            assertThat(row.position()).isEqualTo(3);
        });

        RankLadder unranked = ladderService.ladder("football", LeaderboardScope.FRIENDS, RankFamily.UNRANKED, null,
                null, null);
        assertThat(unranked.rows()).extracting(RankLadder.Row::position).containsExactly(1, 2);
        assertThat(unranked.rows()).extracting(RankLadder.Row::placeInTier).containsExactly(1, 2);
    }

    @Test
    void theGlobalLadderNumbersEachPageFromWhereItStarts() {
        aSmallLadder();
        signedInAs(PLAYER);

        RankLadder around = ladderService.ladder("football", LeaderboardScope.GLOBAL, null, LadderAround.ME, 3, null);
        RankLadder.Row me = around.rows().stream().filter(RankLadder.Row::me).findFirst().orElseThrow();
        RankLadder next = ladderService.ladder("football", LeaderboardScope.GLOBAL, null, null, 3,
                around.nextCursor());

        assertThat(around.rows()).extracting(RankLadder.Row::position)
                .containsExactly(me.position() - 1, me.position(), me.position() + 1);
        assertThat(next.rows().getFirst().position()).isEqualTo(me.position() + 2);
        assertThat(around.rows()).filteredOn(row -> row.userId().equals(MATE)).singleElement()
                .satisfies(row -> assertThat(row.placeInTier()).isEqualTo(me.placeInTier() - 1));
    }

    @Test
    void aFamilyNarrowsTheLadderToOneMetalAndCountsPositionsInsideIt() {
        aSmallLadder();
        signedInAs(PLAYER);

        RankLadder gold = ladderService.ladder("football", LeaderboardScope.FRIENDS, RankFamily.GOLD, null, null, null);

        assertThat(gold.total()).isEqualTo(2);
        assertThat(gold.rows()).extracting(RankLadder.Row::userId).containsExactly(MATE, PLAYER);
        assertThat(gold.rows()).extracting(RankLadder.Row::position).containsExactly(1, 2);

        RankLadder silver = ladderService.ladder("football", LeaderboardScope.FRIENDS, RankFamily.SILVER,
                LadderAround.ME, null, null);
        assertThat(silver.rows()).extracting(RankLadder.Row::userId)
                .as("the caller is gold, so the silver page shows silver only and does not add them")
                .containsExactly(STRANGER);

        assertThat(ladderService.ladder("football", LeaderboardScope.FRIENDS, RankFamily.MASTER, null, null, null)
                .rows()).isEmpty();
    }

    @Test
    void theLadderOpensOnTheCallerAndPagesBothWays() {
        aSmallLadder();
        signedInAs(PLAYER);

        RankLadder around = ladderService.ladder("football", LeaderboardScope.FRIENDS, null, LadderAround.ME, 1, null);

        assertThat(around.rows()).extracting(RankLadder.Row::userId).containsExactly(PLAYER);
        assertThat(around.previousCursor()).isNotNull();
        assertThat(around.nextCursor()).isNotNull();
        assertThat(ladderService.ladder("football", LeaderboardScope.FRIENDS, null, null, 1, around.previousCursor())
                .rows()).extracting(RankLadder.Row::userId).containsExactly(MATE);
        assertThat(ladderService.ladder("football", LeaderboardScope.FRIENDS, null, null, 1, around.nextCursor())
                .rows()).extracting(RankLadder.Row::userId).containsExactly(STRANGER);
    }

    @Test
    void aCallerWithoutASettledBetStillSeesThemselvesAtTheBottom() {
        aSmallLadder();
        signedInAs(NEWBIE);

        RankLadder ladder = ladderService.ladder("football", LeaderboardScope.FRIENDS, null, LadderAround.ME, null, null);

        assertThat(ladder.rows()).extracting(RankLadder.Row::userId).containsExactly(PLAYER, NEWBIE);
        RankLadder.Row me = ladder.rows().getLast();
        assertThat(me.me()).isTrue();
        assertThat(me.tier()).isEqualTo(RankTier.UNRANKED);
        assertThat(me.position()).isEqualTo(2);
        assertThat(me.placeInTier()).isEqualTo(1);
        assertThat(me.progress()).isEqualTo(new RankLadder.Progress(0, 15));
        assertThat(me.previousPosition()).isNull();
    }

    @Test
    void theGlobalLadderHoldsTheSameOrderAmongEveryone() {
        aSmallLadder();
        signedInAs(PLAYER);

        RankLadder ladder = ladderService.ladder("football", LeaderboardScope.GLOBAL, null, LadderAround.ME, 100, null);

        List<UUID> order = ladder.rows().stream().map(RankLadder.Row::userId)
                .filter(id -> id.equals(MATE) || id.equals(PLAYER) || id.equals(STRANGER))
                .toList();
        assertThat(order).containsExactly(MATE, PLAYER, STRANGER);
        assertThat(ladder.rows()).filteredOn(RankLadder.Row::me).singleElement()
                .satisfies(row -> assertThat(row.userId()).isEqualTo(PLAYER));
    }

    @Test
    void aDemoAccountStaysOffTheGlobalLadderOfEveryoneElseButSeesItselfOnIt() {
        aSmallLadder();
        signedInAs(PLAYER);
        RankLadder before = ladderService.ladder("football", LeaderboardScope.GLOBAL, null, LadderAround.ME, 100, null);
        jdbcTemplate.update("update users set demo = true where id = ?", MATE);

        RankLadder ladder = ladderService.ladder("football", LeaderboardScope.GLOBAL, null, LadderAround.ME, 100, null);

        assertThat(ladder.rows()).extracting(RankLadder.Row::userId).doesNotContain(MATE);
        assertThat(ladder.total()).isEqualTo(before.total() - 1);
        assertThat(myPosition(ladder))
                .as("the gold player above no longer counts ahead of the caller")
                .isEqualTo(myPosition(before) - 1);
        assertThat(ladderService.ladder("football", LeaderboardScope.FRIENDS, null, null, null, null).rows())
                .as("friends see a friend whatever the account is")
                .extracting(RankLadder.Row::userId).contains(MATE);

        signedInAs(MATE);
        RankLadder own = ladderService.ladder("football", LeaderboardScope.GLOBAL, null, LadderAround.ME, 100, null);
        assertThat(own.rows()).filteredOn(RankLadder.Row::me).singleElement()
                .satisfies(row -> assertThat(row.userId()).isEqualTo(MATE));
    }

    private static int myPosition(RankLadder ladder) {
        return ladder.rows().stream().filter(RankLadder.Row::me).findFirst().orElseThrow().position();
    }
}
