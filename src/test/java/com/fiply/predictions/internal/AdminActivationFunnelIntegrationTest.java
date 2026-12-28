package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.predictions.internal.AdminActivationFunnel.Step;
import com.fiply.predictions.internal.AdminActivationFunnel.StepRow;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class AdminActivationFunnelIntegrationTest {

    private static final LocalDate DAY = LocalDate.of(2019, 3, 10);
    private static final OffsetDateTime SIGNED_UP = OffsetDateTime.parse("2019-03-10T12:00:00+01:00");
    private static final OffsetDateTime LATER = OffsetDateTime.parse("2019-05-01T12:00:00+02:00");
    private static final UUID GROUP = player(90);

    @Autowired
    AdminActivationFunnelService funnelService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from user_predictions where user_id::text like 'ac7f%'");
        jdbcTemplate.update("delete from group_inviters where user_id::text like 'ac7f%'");
        jdbcTemplate.update("delete from group_members where group_id = ?", GROUP);
        jdbcTemplate.update("delete from groups where id = ?", GROUP);
        jdbcTemplate.update("delete from users where id::text like 'ac7f%'");
    }

    @Test
    void theFunnelFollowsTheSameAccounts_andStepsAloneAreCountedBeside() {
        jdbcTemplate.update("insert into groups (id, name, invite_code, created_at) values (?, 'Funnel', 'FUNNELTEST', ?)",
                GROUP, SIGNED_UP);
        UUID all = account(1, SIGNED_UP, "ACTIVE", false);
        UUID predictedOnly = account(2, SIGNED_UP, "ACTIVE", false);
        UUID groupWithoutPrediction = account(3, SIGNED_UP, "ACTIVE", false);
        account(4, SIGNED_UP, "ACTIVE", false);
        UUID dayBefore = account(5, OffsetDateTime.parse("2019-03-09T23:30:00+01:00"), "ACTIVE", false);
        UUID demo = account(6, SIGNED_UP, "ACTIVE", true);
        UUID deleted = account(7, SIGNED_UP, "DELETED", false);
        for (UUID player : new UUID[]{all, predictedOnly, dayBefore, demo, deleted}) {
            predict(player, 981401);
        }
        predict(all, 981402);
        for (UUID player : new UUID[]{all, groupWithoutPrediction, dayBefore}) {
            join(player);
            invite(player);
        }

        AdminActivationFunnel funnel = funnelService.funnel(DAY, DAY);

        assertThat(funnel.accounts()).isEqualTo(4);
        assertThat(funnel.invitesCountedFrom()).isNotNull();
        assertThat(funnel.steps()).containsExactly(
                new StepRow(Step.PREDICTED, 2, 2),
                new StepRow(Step.JOINED_GROUP, 1, 2),
                new StepRow(Step.INVITED, 1, 2));
    }

    @Test
    void aRangeWithoutAccountsIsAllZeros() {
        AdminActivationFunnel funnel = funnelService.funnel(DAY, DAY);

        assertThat(funnel.accounts()).isZero();
        assertThat(funnel.steps()).hasSize(3).allSatisfy(step -> assertThat(step.players()).isZero());
    }

    private static UUID player(int number) {
        return UUID.fromString("ac7f0000-0000-0000-0000-%012d".formatted(number));
    }

    private UUID account(int number, OffsetDateTime createdAt, String status, boolean demo) {
        UUID id = player(number);
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at, demo)
                values (?, ?, ?, 'USER', ?, 0, ?, ?, ?)
                """, id, "funnel" + number, "funnel" + number + "@example.com", status, createdAt, createdAt, demo);
        return id;
    }

    private void predict(UUID player, long fixture) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id, bet_type,
                                              predicted_home_goals, predicted_away_goals, result, global_points,
                                              created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, 990001, 'EXACT_SCORE', 1, 0, 'PENDING', 0, ?, ?, ?)
                """, UUID.randomUUID(), player, fixture, LATER, LATER, LATER.plusDays(1));
    }

    private void join(UUID player) {
        jdbcTemplate.update("insert into group_members (group_id, user_id, role, joined_at) values (?, ?, 'MEMBER', ?)",
                GROUP, player, LATER);
    }

    private void invite(UUID player) {
        jdbcTemplate.update("insert into group_inviters (user_id, first_invited_at) values (?, ?)", player, LATER);
    }
}
