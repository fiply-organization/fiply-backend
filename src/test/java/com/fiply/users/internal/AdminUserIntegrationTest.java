package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.domain.ClientKind;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/group-crud-seed.sql")
class AdminUserIntegrationTest {

    private static final UUID FRIEND = UUID.fromString("92e00000-0000-0000-0000-000000000002");

    @Autowired
    AdminUserService adminUserService;

    @Autowired
    AdminUserReturnsService returnsService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void accountsAreFoundByPartOfTheEmailOrTheirId() {
        AdminUserPage byEmail = adminUserService.search(AdminUserFilter.matching("FRIEND@example"), 0, 50);
        assertThat(byEmail.users()).extracting(AdminUserView::id).contains(FRIEND);
        assertThat(byEmail.users().stream().filter(user -> user.id().equals(FRIEND)).findFirst().orElseThrow().email())
                .isEqualTo("friend@example.com");

        assertThat(adminUserService.search(AdminUserFilter.matching(FRIEND.toString()), 0, 50).users())
                .extracting(AdminUserView::id).containsExactly(FRIEND);
        assertThat(adminUserService.search(AdminUserFilter.matching(null), 0, 1).users()).hasSize(1);
    }

    @Test
    void accountsAreSortedAndFiltered() {
        insert("admlist-a", "ACTIVE", "ADMIN", 5, "IOS", "2026-11-10T10:00:00Z");
        insert("admlist-B", "SUSPENDED", "USER", 9, "ANDROID", "2026-11-20T10:00:00Z");
        insert("admlist-c", "ACTIVE", "USER", 1, null, null);
        insert("admlist-d", "DELETED", "USER", 0, null, null);

        assertThat(logins(null, null, null, AdminUserSort.NAME, null)).containsExactly("admlist-a", "admlist-B", "admlist-c");
        assertThat(logins(null, null, null, AdminUserSort.POINTS, null)).containsExactly("admlist-B", "admlist-a", "admlist-c");
        assertThat(logins(null, null, null, AdminUserSort.LAST_SEEN, null)).containsExactly("admlist-B", "admlist-a", "admlist-c");
        assertThat(logins(null, null, null, AdminUserSort.LAST_SEEN, Sort.Direction.ASC))
                .as("never seen stays last either way").containsExactly("admlist-a", "admlist-B", "admlist-c");
        assertThat(logins(UserStatus.SUSPENDED, null, null, AdminUserSort.NAME, null)).containsExactly("admlist-B");
        assertThat(logins(UserStatus.DELETED, null, null, AdminUserSort.NAME, null)).containsExactly("admlist-d");
        assertThat(logins(null, UserGlobalRole.ADMIN, null, AdminUserSort.NAME, null)).containsExactly("admlist-a");
        assertThat(logins(null, null, ClientKind.IOS, AdminUserSort.NAME, null)).containsExactly("admlist-a");
    }

    @Test
    void anAccountCountsAsReturnedOnlyWhenItWasSeenThatLongAfterSignUp() {
        LocalDate day = LocalDate.of(2020, 5, 5);
        insert("admlist-a", "ACTIVE", "USER", 0, "IOS", "2020-05-05T20:00:00Z");
        insert("admlist-B", "ACTIVE", "USER", 0, "IOS", "2020-05-13T12:00:00Z");
        insert("admlist-c", "ACTIVE", "USER", 0, null, null);
        jdbcTemplate.update("update users set created_at = '2020-05-05T10:00:00Z' where login like 'admlist-%'");

        assertThat(returnsService.returns(day, day).after()).containsExactly(
                new AdminUserReturns.After(1, 3, 1),
                new AdminUserReturns.After(7, 3, 1),
                new AdminUserReturns.After(30, 3, 0));
        insert("admlist-d", "ACTIVE", "USER", 0, null, null);
        LocalDate today = LocalDate.now();
        assertThat(returnsService.returns(today, today).after())
                .as("an account from today had no time to come back").allMatch(after -> after.accounts() == 0);
    }

    @AfterEach
    void removeListedAccounts() {
        jdbcTemplate.update("delete from users where login like 'admlist-%'");
    }

    private List<String> logins(UserStatus status, UserGlobalRole role, ClientKind client, AdminUserSort sort,
                                Sort.Direction direction) {
        return adminUserService.search(new AdminUserFilter("admlist-", status, role, client, true, sort, direction),
                0, 50).users().stream().map(AdminUserView::login).toList();
    }

    private void insert(String login, String status, String role, int points, String client, String seenAt) {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at, last_seen_client,
                                   last_seen_at, login_generated)
                values (gen_random_uuid(), ?, ?, ?, ?, ?, now(), now(), ?, ?::timestamptz, false)
                """, login, login + "@example.com", role, status, points, client, seenAt);
    }

    @Test
    void oneAccountIsReadWithItsDetails() {
        assertThat(adminUserService.detail(FRIEND).login()).isEqualTo("friend");
        assertThatThrownBy(() -> adminUserService.detail(UUID.randomUUID()))
                .isInstanceOf(PlayerNotFoundException.class);
    }

    @Test
    void statsCoverThirtyDays() {
        AdminUserStats stats = adminUserService.stats();

        assertThat(stats.signUpsPerDay()).hasSize(30);
        assertThat(stats.accounts()).isGreaterThanOrEqualTo(3);
        assertThat(stats.signedUpLast30Days()).isGreaterThanOrEqualTo(stats.signedUpToday());
    }
}
