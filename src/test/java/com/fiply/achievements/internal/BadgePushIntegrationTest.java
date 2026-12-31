package com.fiply.achievements.internal;

import com.fiply.IntegrationTest;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.shared.events.UserPointsRecalculatedEvent;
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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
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
class BadgePushIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("97e00000-0000-0000-0000-0000000000b3");
    private static final long FIRST_FIXTURE = 978101;

    @TestConfiguration
    static class Config {

        @Bean
        @Primary
        Clock badgePushTestClock() {
            return Clock.fixed(Instant.parse("2027-01-20T12:00:00Z"), ZoneOffset.UTC);
        }

        @Bean
        @Primary
        RecordingNotifications badgePushTestNotifications() {
            return new RecordingNotifications();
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
    BadgeListener listener;

    @Autowired
    AdminBadgeTestPushService testPushService;

    @Autowired
    RecordingNotifications notifications;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createPlayer() {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'badgepushplayer', 'badgepushplayer@example.com', 'USER', 'ACTIVE', 0, now(), now())
                """, PLAYER);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        notifications.sent.clear();
        jdbcTemplate.update("delete from admin_actions where action = 'TEST_BADGE_PUSH'");
        jdbcTemplate.update("delete from player_badges where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from user_predictions where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    @Test
    void theSettlementThatCompletesTheChallengeSendsThePush() {
        for (int match = 0; match < 10; match++) {
            jdbcTemplate.update("""
                    insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                                  predicted_home_goals, predicted_away_goals, result, outcome,
                                                  global_points, max_points, created_at, updated_at, kickoff_at)
                    values (gen_random_uuid(), ?, 'MATCH', ?, 1, 'EXACT_SCORE', 1, 0, 'WON', 'WINNER_HIT', 2, 4,
                            now(), now(), '2027-01-10T15:00:00Z'::timestamptz)
                    """, PLAYER, FIRST_FIXTURE + match);
        }

        listener.onPointsRecalculated(new UserPointsRecalculatedEvent(PLAYER, 20,
                Instant.parse("2027-01-20T12:00:00Z")));

        await().atMost(Duration.ofSeconds(10)).until(() -> !notifications.sent.isEmpty());
        assertThat(notifications.sent).containsExactly(
                BadgePushes.earned(PLAYER, YearMonth.of(2027, 1)));
    }

    @Test
    void anAdminCanSendASamplePushWithoutAwardingTheBadge() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                Jwt.withTokenValue("test-token").header("alg", "none").subject(PLAYER.toString()).build()));

        assertThat(testPushService.send(PLAYER)).isEqualTo("2027-01");

        assertThat(notifications.sent).singleElement()
                .satisfies(push -> assertThat(push.data()).containsEntry("type", "BADGE_EARNED"));
        assertThat(jdbcTemplate.queryForObject("select count(*) from player_badges where user_id = ?", Long.class,
                PLAYER)).isZero();
        await().atMost(Duration.ofSeconds(5)).until(() -> jdbcTemplate.queryForObject(
                "select count(*) from admin_actions where action = 'TEST_BADGE_PUSH' and target_id = ?",
                Long.class, PLAYER.toString()) == 1);
    }
}
