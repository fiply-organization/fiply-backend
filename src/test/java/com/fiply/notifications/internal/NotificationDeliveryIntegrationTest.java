package com.fiply.notifications.internal;

import com.fiply.IntegrationTest;
import com.fiply.notifications.DevicePlatform;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import com.fiply.notifications.PushTexts;
import com.fiply.notifications.internal.push.PushSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@IntegrationTest
@Import(NotificationDeliveryIntegrationTest.RecordingSenderConfig.class)
class NotificationDeliveryIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("94e00000-0000-0000-0000-000000000001");
    private static final String TOKEN = "device-token-1";
    private static final String OLD_BUILD_TOKEN = "device-token-old-build";

    @TestConfiguration
    static class RecordingSenderConfig {

        @Bean
        @Primary
        RecordingPushSender recordingPushSender() {
            return new RecordingPushSender();
        }
    }

    static class RecordingPushSender implements PushSender {

        final List<Delivery> sent = new ArrayList<>();

        @Override
        public List<String> send(List<Delivery> deliveries) {
            sent.addAll(deliveries);
            return List.of();
        }
    }

    @Autowired
    NotificationsApi notifications;

    @Autowired
    DeviceRegistrationService registrationService;

    @Autowired
    RecordingPushSender pushSender;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    DeviceTokenRetirement retirement;

    @Autowired
    PlatformTransactionManager transactionManager;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        pushSender.sent.clear();
        jdbcTemplate.update("delete from device_tokens where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from notification_settings where user_id = ?", PLAYER);
    }

    private void signedIn() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(PLAYER.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private static PushMessage message(PushCategory category) {
        return PushMessage.to(PLAYER, category, titleKeyOf(category), "push_key_body", List.of(), Map.of());
    }

    private static String titleKeyOf(PushCategory category) {
        return "push_" + category.name() + "_title";
    }

    @Test
    void aRegisteredDeviceReceivesBothKindsByDefault() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);

        notifications.send(List.of(message(PushCategory.MATCH_GOAL), message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent)
                .as("a fresh account has everything on without touching the settings endpoint")
                .hasSize(2);
    }

    @Test
    void turningGoalsOffLeavesTheResultNotificationAlone() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);
        registrationService.changeSettings(new PushSwitches(true, false, true, true, true, true, true, true, true));

        notifications.send(List.of(message(PushCategory.MATCH_GOAL), message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent).hasSize(1);
        assertThat(pushSender.sent.getFirst().titleKey())
                .as("the surviving delivery must be the result one, not merely any one of the two")
                .isEqualTo(titleKeyOf(PushCategory.MATCH_RESULT));
    }

    @Test
    void turningRanksOffKeepsTheOtherSwitchesAndAnOlderAppLeavesItAlone() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);
        registrationService.changeSettings(new PushSwitches(true, true, true, true, true, true, true, false, true));
        registrationService.changeSettings(new PushSwitches(true, true, true, true, true, null, null, null, null));

        notifications.send(List.of(message(PushCategory.RANKS), message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent).extracting(PushSender.Delivery::titleKey)
                .as("an app that does not send the ranks flag must not turn rank pushes back on")
                .containsExactly(titleKeyOf(PushCategory.MATCH_RESULT));
        assertThat(registrationService.settings().ranks()).isFalse();
    }

    @Test
    void turningBadgesOffSilencesOnlyBadgesAndAnOlderAppLeavesItAlone() {
        signedIn();
        assertThat(registrationService.settings().badges()).isTrue();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);
        registrationService.changeSettings(new PushSwitches(true, true, true, true, true, true, true, true, false));
        registrationService.changeSettings(new PushSwitches(true, true, true, true, true, true, true, true, null));

        notifications.send(List.of(message(PushCategory.BADGES), message(PushCategory.RANKS)));

        assertThat(pushSender.sent).extracting(PushSender.Delivery::titleKey)
                .containsExactly(titleKeyOf(PushCategory.RANKS));
        assertThat(registrationService.settings().badges()).isFalse();
    }

    @Test
    void turningEverythingOffSilencesTheDeviceWithoutUnregisteringIt() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);
        registrationService.changeSettings(new PushSwitches(false, false, false, false, false, false, false, false,
                false));

        notifications.send(List.of(message(PushCategory.MATCH_GOAL), message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent).isEmpty();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from device_tokens where user_id = ?", Integer.class, PLAYER))
                .as("the device stays registered, so turning notifications back on just works")
                .isEqualTo(1);
    }

    @Test
    void aPlayerWithNoDeviceCostsNothing() {
        signedIn();

        notifications.send(List.of(message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent).isEmpty();
    }

    @Test
    void registeringTheSameTokenTwiceKeepsOneRow() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from device_tokens where token = ?", Integer.class, TOKEN)).isEqualTo(1);
    }

    @Test
    void twoRegistrationsOfTheSameNewTokenAtOnceBothGoThrough() throws Exception {
        signedIn();
        AtomicReference<CompletableFuture<Void>> second = new AtomicReference<>();

        new TransactionTemplate(transactionManager).executeWithoutResult(first -> {
            registrationService.register(TOKEN, DevicePlatform.ANDROID, null);
            second.set(CompletableFuture.runAsync(() -> {
                signedIn();
                registrationService.register(TOKEN, DevicePlatform.IOS, PushTexts.RICH);
            }));
            await().atMost(Duration.ofSeconds(10)).until(() -> jdbcTemplate.queryForObject(
                    "select count(*) from pg_stat_activity where wait_event_type = 'Lock' "
                            + "and datname = current_database()", Integer.class) > 0);
        });

        second.get().get(10, TimeUnit.SECONDS);
        assertThat(jdbcTemplate.queryForObject(
                "select platform from device_tokens where token = ?", String.class, TOKEN))
                .as("the app registers on login and on foreground at the same moment; the second one must "
                        + "update the row the first one is still inserting instead of failing on the unique key")
                .isEqualTo("IOS");
    }

    @Test
    void twoSendsRetiringTheSameDeadTokenAtOnceBothGoThrough() throws Exception {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);
        AtomicReference<CompletableFuture<Integer>> second = new AtomicReference<>();

        new TransactionTemplate(transactionManager).executeWithoutResult(first -> {
            jdbcTemplate.update("delete from device_tokens where token = ?", TOKEN);
            second.set(CompletableFuture.supplyAsync(() -> retirement.retire(List.of(TOKEN))));
            await().atMost(Duration.ofSeconds(10)).until(() -> jdbcTemplate.queryForObject(
                    "select count(*) from pg_stat_activity where wait_event_type = 'Lock' "
                            + "and datname = current_database()", Integer.class) > 0);
        });

        assertThat(second.get().get(10, TimeUnit.SECONDS))
                .as("two kickoffs at the same minute both get the same dead token back from Firebase; "
                        + "the one that comes second must not fail on a row that is already gone")
                .isZero();
    }

    @Test
    void onlyADeviceWhoseBuildKnowsTheRichTextsGetsThem() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, PushTexts.RICH);
        registrationService.register(OLD_BUILD_TOKEN, DevicePlatform.IOS, null);

        notifications.send(List.of(message(PushCategory.MATCH_GOAL).withRichText(PushText.of(
                "push_v2_goal_title", List.of("Legia", "1", "0", "Lech"), "push_v2_goal_body",
                List.of("45", "Kowalski")))));

        assertThat(pushSender.sent).hasSize(2);
        PushSender.Delivery rich = deliveryTo(TOKEN);
        assertThat(rich.titleKey()).isEqualTo("push_v2_goal_title");
        assertThat(rich.titleArgs()).containsExactly("Legia", "1", "0", "Lech");
        assertThat(rich.bodyArgs()).containsExactly("45", "Kowalski");
        PushSender.Delivery legacy = deliveryTo(OLD_BUILD_TOKEN);
        assertThat(legacy.titleKey())
                .as("a build without the new keys would show a raw key instead of a text")
                .isEqualTo(titleKeyOf(PushCategory.MATCH_GOAL));
        assertThat(legacy.titleArgs()).isEmpty();
    }

    @Test
    void aRankPushGoesOnlyToBuildsThatKnowTheRankTexts() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, PushTexts.RANKS);
        registrationService.register(OLD_BUILD_TOKEN, DevicePlatform.IOS, PushTexts.RICH);

        notifications.send(List.of(PushMessage.richOnly(PLAYER, PushCategory.RANKS, PushText.of(
                "push_v2_rank_first_title", List.of("Srebro III"), "push_v2_rank_first_body", List.of("Srebro III")),
                Map.of()).requiringPushTexts(PushTexts.RANKS)));

        assertThat(pushSender.sent)
                .as("a build with only the v2 match texts would show the rank key raw, so it gets nothing")
                .extracting(PushSender.Delivery::token).containsExactly(TOKEN);
    }

    @Test
    void aPushWithOnlyRichTextsSkipsTheOldBuilds() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, PushTexts.RICH);
        registrationService.register(OLD_BUILD_TOKEN, DevicePlatform.IOS, null);

        notifications.send(List.of(PushMessage.richOnly(PLAYER, PushCategory.MATCH_LINEUPS, PushText.of(
                "push_v2_lineups_title", List.of("Germany", "Slovakia"), "push_v2_lineups_body",
                List.of("Germany", "Slovakia")), Map.of())));

        assertThat(pushSender.sent)
                .as("a build without the key would show it raw, so it gets nothing")
                .extracting(PushSender.Delivery::token).containsExactly(TOKEN);
        assertThat(deliveryTo(TOKEN).titleKey()).isEqualTo("push_v2_lineups_title");
    }

    @Test
    void reRegisteringWithoutTheFieldFallsBackToTheOriginalTexts() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID, PushTexts.RICH);
        registrationService.register(TOKEN, DevicePlatform.ANDROID, null);

        notifications.send(List.of(message(PushCategory.MATCH_GOAL).withRichText(PushText.of(
                "push_v2_goal_title", List.of(), "push_v2_goal_minute_body", List.of("12")))));

        assertThat(deliveryTo(TOKEN).titleKey())
                .as("the value is overwritten on every registration, so a reinstalled older build gets its keys")
                .isEqualTo(titleKeyOf(PushCategory.MATCH_GOAL));
    }

    private PushSender.Delivery deliveryTo(String token) {
        return pushSender.sent.stream().filter(delivery -> delivery.token().equals(token)).findFirst().orElseThrow();
    }

    @Test
    void settingsComeBackWithDefaultsBeforeAnybodyChangesThem() {
        signedIn();

        NotificationSettingsView settings = registrationService.settings();

        assertThat(settings.matchGoals()).isTrue();
        assertThat(settings.matchResults()).isTrue();
    }
}
