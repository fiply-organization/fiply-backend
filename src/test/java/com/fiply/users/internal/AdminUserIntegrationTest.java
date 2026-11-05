package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/group-crud-seed.sql")
class AdminUserIntegrationTest {

    private static final UUID FRIEND = UUID.fromString("92e00000-0000-0000-0000-000000000002");

    @Autowired
    AdminUserService adminUserService;

    @Test
    void accountsAreFoundByPartOfTheEmailOrTheirId() {
        AdminUserPage byEmail = adminUserService.search("FRIEND@example", 0, 50);
        assertThat(byEmail.users()).extracting(AdminUserView::id).contains(FRIEND);
        assertThat(byEmail.users().stream().filter(user -> user.id().equals(FRIEND)).findFirst().orElseThrow().email())
                .isEqualTo("friend@example.com");

        assertThat(adminUserService.search(FRIEND.toString(), 0, 50).users())
                .extracting(AdminUserView::id).containsExactly(FRIEND);
        assertThat(adminUserService.search(null, 0, 1).users()).hasSize(1);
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
