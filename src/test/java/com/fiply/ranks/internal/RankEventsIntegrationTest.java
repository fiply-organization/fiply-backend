package com.fiply.ranks.internal;

import com.fiply.IntegrationTest;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.ranks.RankFamily;
import com.fiply.ranks.RankLadderApi;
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
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@IntegrationTest
@Sql("/db/rank-seed.sql")
class RankEventsIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("a7e00000-0000-0000-0000-000000000005");
    private static final UUID QUIET = UUID.fromString("a7e00000-0000-0000-0000-000000000004");
    private static final long LEAGUE = 977003L;

    @TestConfiguration
    static class Config {

        @Bean
        @Primary
        MovableClock rankEventsTestClock() {
            return new MovableClock();
        }

        @Bean
        @Primary
        RecordingNotifications rankEventsTestNotifications() {
            return new RecordingNotifications();
        }
    }

    static class MovableClock extends Clock {

        private volatile Instant now = Instant.parse("2027-03-01T12:00:00Z");

        void set(String instant) {
            now = Instant.parse(instant);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    static class RecordingNotifications implements NotificationsApi {

        final List<PushMessage> sent = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void send(Collection<PushMessage> messages) {
            sent.addAll(messages);
        }

        @Override
        public Set<UUID> reachable(PushCategory category, int pushTexts) {
            return Set.of();
        }
    }

    @Autowired
    RankService rankService;

    @Autowired
    RankEventService eventService;

    @Autowired
    RankAnnouncements announcements;

    @Autowired
    MovableClock clock;

    @Autowired
    RecordingNotifications notifications;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    AdminRankTestPushService testPushService;

    @Autowired
    RankElite elite;

    @Autowired
    RankLadderApi ladder;

    @BeforeEach
    void reset() {
        notifications.sent.clear();
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (UUID player : List.of(PLAYER, QUIET)) {
            jdbcTemplate.update("delete from user_predictions where user_id = ?", player);
            jdbcTemplate.update("delete from rank_events where user_id = ?", player);
            jdbcTemplate.update("delete from rank_elite_cuts where user_id = ?", player);
            jdbcTemplate.update("delete from rank_changes where user_id = ?", player);
            jdbcTemplate.update("delete from rank_days where user_id = ?", player);
            jdbcTemplate.update("delete from player_rank_seasons where user_id = ?", player);
        }
        jdbcTemplate.update("delete from rank_announcements where season_key like '2027-%'");
        jdbcTemplate.update("delete from rank_seasons where season_key like '2027-%'");
        clock.set("2027-03-01T12:00:00Z");
    }

    private void matchBets(UUID player, int count, OffsetDateTime firstKickoff, Duration apart) {
        for (int n = 0; n < count; n++) {
            OffsetDateTime kickoff = firstKickoff.plus(apart.multipliedBy(n));
            jdbcTemplate.update("""
                    insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id,
                                                  fixture_season_year, bet_type, predicted_home_goals,
                                                  predicted_away_goals, result, outcome, global_points, max_points,
                                                  settled_at, created_at, updated_at, kickoff_at)
                    values (?, ?, 'MATCH', ?, ?, 2026, 'EXACT_SCORE', 1, 0, 'WON', 'EXACT_HIT', 4, 4, ?, now(), now(), ?)
                    """, UUID.randomUUID(), player, 979000L + n + (player.equals(QUIET) ? 500 : 0), LEAGUE,
                    kickoff.plusHours(2), kickoff);
        }
    }

    private void playedIn2026(UUID player, String lastSettledAt) {
        jdbcTemplate.update("""
                insert into player_rank_seasons (user_id, sport, season_key, settled_count, tier, tier_index, bar,
                                                 shield_left, bets_since_placement, accuracy, form_z, peak_tier,
                                                 changed_at, last_settled_at, last_bet_id, updated_at)
                values (?, 'FOOTBALL', '2026-AUTUMN', 3, 'UNRANKED', -1, 0, 0, 0, 1.0, null, null,
                        null, cast(? as timestamptz), null, now())
                """, player, lastSettledAt);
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

    private List<PushMessage> sentOfType(String type) {
        synchronized (notifications.sent) {
            return notifications.sent.stream().filter(message -> type.equals(message.data().get("type"))).toList();
        }
    }

    @Test
    void theFirstRankIsNewsAndOnePushAndAReplayRepeatsNeither() {
        matchBets(PLAYER, 15, OffsetDateTime.parse("2027-02-28T15:00:00Z"), Duration.ofMinutes(10));

        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);
        List<RankEventView> news = eventService.myUnseen(RankSport.FOOTBALL);

        assertThat(news).extracting(RankEventView::type).containsExactly(RankEventType.FIRST_RANK);
        RankEventView first = news.getFirst();
        assertThat(first.seasonKey()).isEqualTo("2027-SPRING");
        assertThat(first.act()).isEqualTo(1);
        assertThat(first.tier().isRanked()).isTrue();
        assertThat(first.sport()).isEqualTo(RankSport.FOOTBALL);
        assertThat(first.previousProgress()).isNull();
        assertThat(first.progress()).as("the first rank starts at the placement bar").isEqualTo(50);
        await().atMost(Duration.ofSeconds(5)).until(() -> !sentOfType("RANK_FIRST").isEmpty());
        PushMessage push = sentOfType("RANK_FIRST").getFirst();
        assertThat(push.category()).isEqualTo(PushCategory.RANKS);
        assertThat(push.data()).containsEntry("eventId", String.valueOf(first.id()))
                .containsEntry("sport", RankSport.FOOTBALL);
        assertThat(push.richText().titleKey()).isEqualTo("push_v2_rank_first_title");
        assertThat(push.textFor(2)).as("not for a build that knows only the v2 match texts").isEmpty();
        assertThat(push.richText().bodyArgs()).containsExactly(RankPushes.name(first.tier()));

        rankService.recalculate(PLAYER);
        eventService.markSeen(first.id());

        assertThat(eventService.myUnseen(RankSport.FOOTBALL)).as("seen news leaves the list").isEmpty();
        assertThat(jdbcTemplate.queryForObject("select count(*) from rank_events where user_id = ?", Integer.class,
                PLAYER)).as("a replay of the same bets keeps the one event").isEqualTo(1);
        assertThat(sentOfType("RANK_FIRST")).as("and sends no second push").hasSize(1);
    }

    @Test
    void aRankReachedLongAgoIsRecordedAsAlreadySeenAndWithoutAPush() {
        matchBets(PLAYER, 15, OffsetDateTime.parse("2027-01-10T15:00:00Z"), Duration.ofDays(1));

        rankService.recalculate(PLAYER);
        signedInAs(PLAYER);

        assertThat(eventService.myUnseen(RankSport.FOOTBALL)).isEmpty();
        assertThat(jdbcTemplate.queryForObject("select count(*) from rank_events where user_id = ?", Integer.class,
                PLAYER)).isEqualTo(1);
        assertThat(sentOfType("RANK_FIRST")).isEmpty();
    }

    @Test
    void theTestSeasonOf2026HasNoEvents() {
        clock.set("2026-12-10T12:00:00Z");
        matchBets(PLAYER, 15, OffsetDateTime.parse("2026-12-09T15:00:00Z"), Duration.ofMinutes(10));

        rankService.recalculate(PLAYER);

        assertThat(jdbcTemplate.queryForObject("select count(*) from rank_events where user_id = ?", Integer.class,
                PLAYER)).isZero();
    }

    @Test
    void actOneOf2027IsAnnouncedOnceToThoseWhoPlayedInTheLastMonthOf2026() {
        clock.set("2027-01-01T09:00:00Z");
        playedIn2026(PLAYER, "2026-12-15T20:00:00Z");
        playedIn2026(QUIET, "2026-10-15T20:00:00Z");

        List<PushMessage> due = announcements.due();

        assertThat(due).extracting(PushMessage::userId).containsExactly(PLAYER);
        assertThat(due.getFirst().data()).containsEntry("type", "ACT_STARTED").containsEntry("seasonKey", "2027-SPRING");
        assertThat(due.getFirst().richText().bodyArgs()).containsExactly("2027", "I", "13.06");
        assertThat(announcements.due()).as("announced once, the next run sends nothing").isEmpty();
    }

    @Test
    void theEndOfActOneIsRemindedAndThenRecordedWithTheFinalRank() {
        clock.set("2027-03-01T12:00:00Z");
        matchBets(PLAYER, 15, OffsetDateTime.parse("2027-02-01T15:00:00Z"), Duration.ofDays(1));
        rankService.recalculate(PLAYER);
        String finalTier = jdbcTemplate.queryForObject(
                "select tier from player_rank_seasons where user_id = ? and season_key = '2027-SPRING'", String.class,
                PLAYER);

        clock.set("2027-06-10T08:00:00Z");
        List<PushMessage> reminder = announcements.due();
        clock.set("2027-06-14T08:00:00Z");
        List<PushMessage> ended = announcements.due();
        signedInAs(PLAYER);

        assertThat(reminder).singleElement().satisfies(push -> {
            assertThat(push.data()).containsEntry("type", "ACT_ENDING");
            assertThat(push.richText().bodyArgs()).containsExactly("2027", "I", "3", "13.06");
        });
        assertThat(ended).singleElement().satisfies(push -> {
            assertThat(push.data()).containsEntry("type", "ACT_ENDED");
            assertThat(push.richText().titleKey()).isEqualTo("push_v2_act_ended_title");
            assertThat(push.richText().bodyArgs()).containsExactly("2027", "I",
                    RankPushes.name(com.fiply.ranks.RankTier.valueOf(finalTier)), "17.07");
        });
        assertThat(eventService.myUnseen(RankSport.FOOTBALL)).filteredOn(e -> e.type() == RankEventType.ACT_ENDED)
                .singleElement().satisfies(event -> {
                    assertThat(event.tier().name()).isEqualTo(finalTier);
                    assertThat(event.nextStartsOn()).hasToString("2027-07-17");
                    assertThat(ended.getFirst().data()).containsEntry("eventId", String.valueOf(event.id()));
                });
    }

    @Test
    void theDailyCheckMakesThePoolFiplyEliteOrderedByTheUncappedScore() {
        matchBets(PLAYER, 160, OffsetDateTime.parse("2027-02-20T15:00:00Z"), Duration.ofMinutes(10));
        matchBets(QUIET, 130, OffsetDateTime.parse("2027-02-20T15:00:00Z"), Duration.ofMinutes(10));
        rankService.recalculate(PLAYER);
        rankService.recalculate(QUIET);
        signedInAs(QUIET);
        RankView waiting = rankService.myRank(RankSport.FOOTBALL);

        assertThat(waiting.tier()).isEqualTo(RankTier.DIAMOND_5);
        assertThat(waiting.rating()).isEqualTo(100);
        assertThat(waiting.eliteScore()).isNotNull();
        assertThat(waiting.position()).isEqualTo(2);
        assertThat(waiting.eliteCutScore()).as("Fiply Elite still has free places").isNull();

        clock.set("2027-03-01T09:00:00Z");
        assertThat(elite.cut()).isEqualTo(2);
        assertThat(elite.cut()).as("a second check the same day moves nobody").isZero();
        rankService.recalculate(PLAYER);

        RankView second = rankService.myRank(RankSport.FOOTBALL);
        signedInAs(PLAYER);
        RankView first = rankService.myRank(RankSport.FOOTBALL);
        assertThat(first.tier()).isEqualTo(RankTier.MASTER);
        assertThat(first.position()).isEqualTo(1);
        assertThat(first.eliteScore()).isGreaterThan(second.eliteScore());
        assertThat(first.aboveScore()).isNull();
        assertThat(first.leadOverSecond()).isEqualTo(first.eliteScore() - second.eliteScore());
        assertThat(second.tier()).isEqualTo(RankTier.MASTER);
        assertThat(second.position()).isEqualTo(2);
        assertThat(second.aboveScore()).isEqualTo(first.eliteScore());
        assertThat(second.leadOverSecond()).isNull();
        assertThat(eventService.myUnseen(RankSport.FOOTBALL)).filteredOn(e -> e.type() == RankEventType.PROMOTED)
                .singleElement().satisfies(event -> {
                    assertThat(event.previousTier()).isEqualTo(RankTier.DIAMOND_5);
                    assertThat(event.tier()).isEqualTo(RankTier.MASTER);
                    assertThat(event.progress()).isEqualTo(100);
                });
        await().atMost(Duration.ofSeconds(5)).until(() -> sentOfType("RANK_UP").size() == 2);
        assertThat(sentOfType("RANK_UP")).allSatisfy(push -> assertThat(push.richText().bodyArgs())
                .containsExactly("Diament V", "Fiply Elite"));
        assertThat(ladder.ladder(RankSport.FOOTBALL, null, Set.of(), RankFamily.MASTER, PLAYER, 0, 10).entries())
                .extracting(RankLadderApi.LadderEntry::userId, RankLadderApi.LadderEntry::eliteScore)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(PLAYER, first.eliteScore()),
                        org.assertj.core.groups.Tuple.tuple(QUIET, second.eliteScore()));
    }

    @Test
    void anAdminCanSendAPlayerOneSamplePushOfEveryRankKindWithoutTouchingTheirRank() {
        signedInAs(QUIET);

        List<String> types = testPushService.sendEveryKind(PLAYER);

        assertThat(types).containsExactly("RANK_FIRST", "RANK_UP", "RANK_DOWN", "ACT_STARTED", "ACT_ENDING",
                "ACT_ENDED", "SEASON_ENDED");
        assertThat(notifications.sent).hasSize(7)
                .allSatisfy(push -> {
                    assertThat(push.userId()).isEqualTo(PLAYER);
                    assertThat(push.category()).isEqualTo(PushCategory.RANKS);
                    assertThat(push.data()).doesNotContainKey("eventId");
                });
        assertThat(sentOfType("RANK_UP").getFirst().richText().bodyArgs()).containsExactly("Diament V", "Fiply Elite");
        assertThat(sentOfType("ACT_STARTED").getFirst().richText().bodyArgs()).containsExactly("2027", "I", "13.06");
        assertThat(jdbcTemplate.queryForObject("select count(*) from rank_events where user_id = ?", Long.class, PLAYER))
                .as("a test push is not rank news").isZero();
        await().atMost(Duration.ofSeconds(5)).until(() -> jdbcTemplate.queryForObject(
                "select count(*) from admin_actions where action = 'TEST_RANK_PUSHES' and target_id = ?",
                Long.class, PLAYER.toString()) == 1);
        jdbcTemplate.update("delete from admin_actions where action = 'TEST_RANK_PUSHES'");
    }
}
