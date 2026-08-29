package com.typer.notifications.internal;

import com.typer.TestcontainersConfiguration;
import com.typer.notifications.DevicePlatform;
import com.typer.notifications.NotificationsApi;
import com.typer.notifications.PushCategory;
import com.typer.notifications.PushMessage;
import com.typer.notifications.internal.push.PushSender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "football.sync.enabled=false")
@Import({TestcontainersConfiguration.class, NotificationDeliveryIntegrationTest.RecordingSenderConfig.class})
class NotificationDeliveryIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("94e00000-0000-0000-0000-000000000001");
    private static final String TOKEN = "device-token-1";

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
        return PushMessage.to(PLAYER, category, titleKeyOf(category), "push.key.body", List.of(), Map.of());
    }

    private static String titleKeyOf(PushCategory category) {
        return "push." + category.name() + ".title";
    }

    @Test
    void aRegisteredDeviceReceivesBothKindsByDefault() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID);

        notifications.send(List.of(message(PushCategory.MATCH_GOAL), message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent)
                .as("a fresh account has everything on without touching the settings endpoint")
                .hasSize(2);
    }

    @Test
    void turningGoalsOffLeavesTheResultNotificationAlone() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID);
        registrationService.changeSettings(false, true);

        notifications.send(List.of(message(PushCategory.MATCH_GOAL), message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent).hasSize(1);
        assertThat(pushSender.sent.getFirst().titleKey())
                .as("the surviving delivery must be the result one, not merely any one of the two")
                .isEqualTo(titleKeyOf(PushCategory.MATCH_RESULT));
    }

    @Test
    void turningEverythingOffSilencesTheDeviceWithoutUnregisteringIt() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID);
        registrationService.changeSettings(false, false);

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
        registrationService.register(TOKEN, DevicePlatform.ANDROID);
        registrationService.register(TOKEN, DevicePlatform.ANDROID);

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from device_tokens where token = ?", Integer.class, TOKEN)).isEqualTo(1);
    }

    @Test
    void settingsComeBackWithDefaultsBeforeAnybodyChangesThem() {
        signedIn();

        NotificationSettingsView settings = registrationService.settings();

        assertThat(settings.matchGoals()).isTrue();
        assertThat(settings.matchResults()).isTrue();
        assertThat(settings.muted()).isFalse();
        assertThat(settings.mutedUntil()).isNull();
    }

    @Test
    void mutingSilencesEveryCategoryAtOnce() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID);

        NotificationSettingsView settings = registrationService.mute(Duration.ofMinutes(15));
        notifications.send(List.of(message(PushCategory.MATCH_GOAL), message(PushCategory.MATCH_RESULT)));

        assertThat(settings.muted()).isTrue();
        assertThat(settings.mutedUntil()).isNotNull();
        assertThat(settings.matchGoals()).as("the categories keep their state while muted").isTrue();
        assertThat(pushSender.sent).isEmpty();
    }

    @Test
    void anIndefiniteMuteHasNoDeadline() {
        signedIn();

        NotificationSettingsView settings = registrationService.mute(null);

        assertThat(settings.muted()).isTrue();
        assertThat(settings.mutedUntil()).isNull();
    }

    @Test
    void unmutingBringsBackTheCategoriesThatWereOn() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID);
        registrationService.changeSettings(false, true);
        registrationService.mute(Duration.ofMinutes(15));

        NotificationSettingsView settings = registrationService.unmute();
        notifications.send(List.of(message(PushCategory.MATCH_GOAL), message(PushCategory.MATCH_RESULT)));

        assertThat(settings.muted()).isFalse();
        assertThat(pushSender.sent)
                .as("goals stay off because that is what the player chose, results come back")
                .hasSize(1);
    }

    @Test
    void anExpiredMuteStopsCountingWithoutAnybodyCleaningItUp() {
        signedIn();
        registrationService.register(TOKEN, DevicePlatform.ANDROID);
        registrationService.mute(Duration.ofMinutes(15));
        jdbcTemplate.update("update notification_settings set muted_until = now() - interval '1 minute' "
                + "where user_id = ?", PLAYER);

        notifications.send(List.of(message(PushCategory.MATCH_RESULT)));

        assertThat(pushSender.sent).hasSize(1);
        assertThat(registrationService.settings().muted()).isFalse();
    }
}
