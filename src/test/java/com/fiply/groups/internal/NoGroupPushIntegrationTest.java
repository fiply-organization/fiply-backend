package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import com.fiply.groups.internal.port.UserDirectoryPort;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushCategory;
import com.fiply.notifications.PushMessage;
import com.fiply.notifications.PushText;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class NoGroupPushIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("b2e00000-0000-0000-0000-000000000001");
    private static final UUID GROUP = UUID.fromString("b2e00000-0000-0000-0000-0000000000aa");

    @Autowired
    NoGroupPushes pushes;

    @Autowired
    UserDirectoryPort userDirectory;

    @Autowired
    NotificationsApi notificationsApi;

    @Autowired
    GroupCommandService commandService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    Clock clock;

    private final List<PushMessage> sent = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from group_members where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from groups where id = ?", GROUP);
        jdbcTemplate.update("delete from device_tokens where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from notification_settings where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from no_group_pushes where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    @Test
    void aPlayerWithoutAGroupIsRemindedOnceADayAfterSigningUp() {
        player("ACTIVE", false, false, 25);
        device(5);

        run();
        run();

        assertThat(sent).singleElement().satisfies(message -> {
            assertThat(message.userId()).isEqualTo(PLAYER);
            assertThat(message.category()).isEqualTo(PushCategory.NO_GROUP);
            assertThat(message.data()).containsOnlyKeys("type").containsEntry("type", "NO_GROUP");
            assertThat(message.textFor(4)).isEmpty();
            assertThat(message.textFor(5)).isEqualTo(Optional.of(
                    PushText.of("push_v2_no_group_title", List.of(), "push_v2_no_group_body", List.of())));
        });
    }

    @Test
    void aFreshAccountWaitsItsFirstDay() {
        player("ACTIVE", false, false, 23);
        device(5);

        run();

        assertThat(sent).isEmpty();
    }

    @Test
    void aMemberOfAGroupHearsNothing() {
        player("ACTIVE", false, false, 25);
        device(5);
        jdbcTemplate.update("insert into groups (id, name, invite_code, created_at) values (?, 'NO GROUP', 'NGRPTEST', now())",
                GROUP);
        jdbcTemplate.update("insert into group_members (group_id, user_id, role, joined_at) values (?, ?, 'OWNER', now())",
                GROUP, PLAYER);

        run();

        assertThat(sent).isEmpty();
    }

    @Test
    void anOldBuildDoesNotUseUpTheOnlyReminder() {
        player("ACTIVE", false, false, 25);
        device(4);
        run();
        assertThat(sent).isEmpty();

        jdbcTemplate.update("update device_tokens set push_texts = 5 where user_id = ?", PLAYER);
        run();

        assertThat(sent).hasSize(1);
    }

    @Test
    void theGroupInvitesSwitchTurnsItOff() {
        player("ACTIVE", false, false, 25);
        device(5);
        jdbcTemplate.update("""
                insert into notification_settings (user_id, match_start, match_goals, match_results, friends, groups,
                                                   group_invites, match_lineups, ranks, updated_at)
                values (?, true, true, true, true, true, false, true, true, now())
                """, PLAYER);

        run();

        assertThat(sent).isEmpty();
    }

    @Test
    void suspendedNamelessAndDemoAccountsHearNothing() {
        player("SUSPENDED", false, false, 25);
        device(5);
        run();
        jdbcTemplate.update("update users set status = 'ACTIVE', login_generated = true where id = ?", PLAYER);
        run();
        jdbcTemplate.update("update users set login_generated = false, demo = true where id = ?", PLAYER);
        run();

        assertThat(sent).isEmpty();
    }

    @Test
    void aDeletedAccountLeavesNoTraceOfTheReminder() {
        player("ACTIVE", false, false, 25);
        device(5);
        run();
        assertThat(pushes.sentAt(PLAYER)).isPresent();

        commandService.forgetMember(PLAYER);

        assertThat(pushes.sentAt(PLAYER)).isEmpty();
    }

    private void run() {
        new NoGroupPushJob(pushes, userDirectory, new RecordingNotifications(), clock).remindPlayersWithoutAGroup();
    }

    private void player(String status, boolean nameless, boolean demo, int hoursAgo) {
        OffsetDateTime createdAt = OffsetDateTime.now(clock).minusHours(hoursAgo);
        jdbcTemplate.update("""
                insert into users (id, login, login_generated, email, role, status, demo, points, created_at, updated_at)
                values (?, 'nogroup1', ?, 'nogroup1@example.com', 'USER', ?, ?, 0, ?, ?)
                """, PLAYER, nameless, status, demo, createdAt, createdAt);
    }

    private void device(int pushTexts) {
        jdbcTemplate.update("""
                insert into device_tokens (user_id, token, platform, push_texts, created_at, last_seen_at)
                values (?, 'no-group-token', 'IOS', ?, now(), now())
                """, PLAYER, pushTexts);
    }

    private class RecordingNotifications implements NotificationsApi {

        @Override
        public void send(Collection<PushMessage> messages) {
            messages.stream().filter(message -> message.userId().equals(PLAYER)).forEach(sent::add);
        }

        @Override
        public Set<UUID> reachable(PushCategory category, int pushTexts) {
            return notificationsApi.reachable(category, pushTexts);
        }
    }
}
