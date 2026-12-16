package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/group-limits-seed.sql")
class GroupLimitsIntegrationTest {

    private static final long A = 979001L;
    private static final long B = 979002L;
    private static final long C = 979003L;
    private static final long D = 979004L;
    private static final long FINISHED = 979005L;

    @Autowired
    GroupCommandService commandService;

    @Autowired
    GroupQueryService queryService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    TransactionTemplate transactionTemplate;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        redis.delete(redis.keys("groups:wrong-invite-codes:*"));
        jdbcTemplate.update("delete from group_season_members where group_id in (select id from groups where name like 'LIMIT %')");
        jdbcTemplate.update("delete from group_leagues where group_id in (select id from groups where name like 'LIMIT %')");
        jdbcTemplate.update("delete from group_members where group_id in (select id from groups where name like 'LIMIT %')");
        jdbcTemplate.update("delete from groups where name like 'LIMIT %'");
    }

    private static UUID player(int number) {
        return UUID.fromString("a1e00000-0000-0000-0000-%012d".formatted(number));
    }

    private void signedInAs(UUID userId) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
    }

    private UUID groupOf(int players, List<Long> leagues) {
        signedInAs(player(1));
        UUID groupId = commandService.createGroup("LIMIT Ekipa", leagues);
        String code = inviteCode(groupId);
        for (int number = 2; number <= players; number++) {
            signedInAs(player(number));
            commandService.joinByCode(code);
        }
        signedInAs(player(1));
        return groupId;
    }

    private String inviteCode(UUID groupId) {
        return jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);
    }

    private static void refusedFor(Throwable thrown, GroupLimitException.Reason reason, int limit) {
        assertThat(thrown).isInstanceOfSatisfying(GroupLimitException.class, e -> {
            assertThat(e.reason()).isEqualTo(reason);
            assertThat(e.limit()).isEqualTo(limit);
        });
    }

    @Test
    void aMemberLeavingWhileTheyAreMadeOwnerCannotLeaveTheGroupWithoutOne() throws Exception {
        UUID groupId = groupOf(3, List.of());
        CountDownLatch handedOver = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> handOver = executor.submit(() -> {
                signedInAs(player(1));
                transactionTemplate.executeWithoutResult(status -> {
                    commandService.handOver(groupId, player(2));
                    handedOver.countDown();
                    try {
                        release.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
                return null;
            });
            assertThat(handedOver.await(10, TimeUnit.SECONDS)).isTrue();
            Future<?> leave = executor.submit(() -> {
                signedInAs(player(2));
                commandService.leave(groupId);
                return null;
            });
            Thread.sleep(300);
            assertThat(leave.isDone()).as("leaving waits for the hand-over holding the group").isFalse();
            release.countDown();
            handOver.get(10, TimeUnit.SECONDS);

            assertThatThrownBy(() -> leave.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(OwnerCannotLeaveException.class);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from group_members where group_id = ? and role = 'OWNER'", Long.class, groupId))
                .isEqualTo(1);
    }

    @Test
    void theGroupTellsItsLimits() {
        GroupDetail detail = queryService.detail(groupOf(1, List.of()));

        assertThat(detail.memberLimit()).isEqualTo(10);
        assertThat(detail.competitionLimit()).isEqualTo(3);
    }

    @Test
    void aGroupIsCreatedWithAtMostThreeCompetitions() {
        signedInAs(player(1));

        assertThatThrownBy(() -> commandService.createGroup("LIMIT Za dużo", List.of(A, B, C, D)))
                .satisfies(e -> refusedFor(e, GroupLimitException.Reason.COMPETITION_LIMIT_REACHED, 3));
        assertThat(jdbcTemplate.queryForObject("select count(*) from groups where name like 'LIMIT %'", Long.class))
                .isZero();
        UUID groupId = commandService.createGroup("LIMIT Akurat", List.of(A, B, C, A));
        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(A, B, C);
    }

    @Test
    void theOwnerCannotAddAFourthCompetition() {
        UUID groupId = groupOf(1, List.of(A, B, C));

        assertThatThrownBy(() -> commandService.update(groupId, "LIMIT Ekipa", List.of(A, B, C, D)))
                .satisfies(e -> refusedFor(e, GroupLimitException.Reason.COMPETITION_LIMIT_REACHED, 3));
        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(A, B, C);
        assertThatCode(() -> commandService.update(groupId, "LIMIT Ekipa", List.of(A, B, D)))
                .doesNotThrowAnyException();
        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(A, B, D);
    }

    @Test
    void aFinishedSeasonFreesItsPlace() {
        UUID groupId = groupOf(1, List.of(FINISHED, A, B));

        commandService.update(groupId, "LIMIT Ekipa", List.of(A, B, C));

        GroupDetail detail = queryService.detail(groupId);
        assertThat(detail.leagueApiIds()).containsExactly(A, B, C);
        assertThat(detail.seasons()).extracting(GroupDetail.TrackedSeason::leagueApiId).contains(FINISHED);
    }

    @Test
    void aGroupAlreadyOverTheLimitKeepsItsCompetitionsButCannotGrow() {
        UUID groupId = groupOf(1, List.of(A, B, C));
        jdbcTemplate.update("insert into group_leagues (group_id, league_api_id, season_year) values (?, ?, 2026)",
                groupId, D);

        assertThatCode(() -> commandService.update(groupId, "LIMIT Nowa nazwa", List.of(A, B, C, D)))
                .doesNotThrowAnyException();
        assertThat(queryService.detail(groupId).name()).isEqualTo("LIMIT Nowa nazwa");
        commandService.update(groupId, "LIMIT Nowa nazwa", List.of(A, B));
        assertThatThrownBy(() -> commandService.update(groupId, "LIMIT Nowa nazwa", List.of(A, B, C, D)))
                .satisfies(e -> refusedFor(e, GroupLimitException.Reason.COMPETITION_LIMIT_REACHED, 3));
    }

    @Test
    void aPlayerAlreadyInTwentyGroupsCannotJoinAnother() {
        for (int number = 1; number <= 20; number++) {
            UUID groupId = UUID.randomUUID();
            jdbcTemplate.update("insert into groups (id, name, invite_code, created_at) values (?, ?, ?, now())",
                    groupId, "LIMIT Pelna " + number, "LIMQ%04d".formatted(number));
            jdbcTemplate.update("insert into group_members (group_id, user_id, role, joined_at) "
                    + "values (?, ?, 'MEMBER', now())", groupId, player(11));
        }
        String code = inviteCode(groupOf(1, List.of()));

        signedInAs(player(11));
        assertThatThrownBy(() -> commandService.joinByCode(code))
                .satisfies(e -> refusedFor(e, GroupLimitException.Reason.GROUP_LIMIT_REACHED, 20));
        assertThat(queryService.limits().joinedGroupLimit()).isEqualTo(20);
    }

    @Test
    void theEleventhPlayerIsTurnedAway() {
        UUID groupId = groupOf(10, List.of());
        String code = inviteCode(groupId);

        signedInAs(player(11));
        GroupInvitation invitation = queryService.invitation(code, null);
        assertThat(invitation.full()).isTrue();
        assertThat(invitation.memberCount()).isEqualTo(10);
        assertThat(invitation.memberLimit()).isEqualTo(10);
        assertThatThrownBy(() -> commandService.joinByCode(code))
                .satisfies(e -> refusedFor(e, GroupLimitException.Reason.GROUP_FULL, 10));

        signedInAs(player(5));
        assertThat(queryService.invitation(code, null).full()).isFalse();
        assertThat(commandService.joinByCode(code).alreadyMember()).isTrue();
        assertThat(queryService.detail(groupId).members()).hasSize(10);
    }

    @Test
    void twoPlayersRacingForTheLastPlaceLeaveTheGroupAtTen() throws Exception {
        UUID groupId = groupOf(9, List.of());
        String code = inviteCode(groupId);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Boolean>> joins = new ArrayList<>();
        for (int number : List.of(10, 11)) {
            joins.add(() -> {
                signedInAs(player(number));
                start.await();
                try {
                    commandService.joinByCode(code);
                    return true;
                } catch (GroupLimitException e) {
                    return false;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
        }

        List<Boolean> joined = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            List<Future<Boolean>> results = joins.stream().map(pool::submit).toList();
            start.countDown();
            for (Future<Boolean> result : results) {
                joined.add(get(result));
            }
        }

        assertThat(joined).containsExactlyInAnyOrder(true, false);
        assertThat(jdbcTemplate.queryForObject("select count(*) from group_members where group_id = ?",
                Long.class, groupId)).isEqualTo(10);
    }

    @Test
    void anAdminIsNotHeldByTheLimits() {
        UUID groupId = groupOf(10, List.of(A, B, C));

        commandService.adminAddMember(groupId, player(11));
        commandService.adminUpdate(groupId, "LIMIT Ekipa", List.of(A, B, C, D));

        GroupDetail detail = queryService.detail(groupId);
        assertThat(detail.members()).hasSize(11);
        assertThat(detail.leagueApiIds()).containsExactly(A, B, C, D);
    }

    @Test
    void anAdminTakesTheOwnerOutAndTheGroupPassesOn() {
        UUID groupId = groupOf(3, List.of());
        String code = inviteCode(groupId);

        commandService.adminRemoveMember(groupId, player(1));

        signedInAs(player(2));
        GroupDetail detail = queryService.detail(groupId);
        assertThat(detail.members()).extracting(GroupDetail.Member::userId).containsExactly(player(2), player(3));
        assertThat(detail.iAmOwner()).isTrue();
        assertThat(detail.inviteCode()).isNotEqualTo(code);
    }

    @Test
    void takingOutTheLastPlayerOrDeletingRemovesTheGroup() {
        UUID alone = groupOf(1, List.of(A));
        commandService.adminRemoveMember(alone, player(1));
        assertThat(jdbcTemplate.queryForObject("select count(*) from groups where id = ?", Long.class, alone)).isZero();

        UUID crowded = groupOf(3, List.of(A));
        commandService.adminDelete(crowded);
        assertThat(jdbcTemplate.queryForObject("select count(*) from groups where id = ?", Long.class, crowded))
                .isZero();
    }

    @Test
    void anAdminCannotPutInSomebodyWhoDoesNotExist() {
        UUID groupId = groupOf(1, List.of());

        assertThatThrownBy(() -> commandService.adminAddMember(groupId, UUID.randomUUID()))
                .isInstanceOf(InvalidGroupException.class);
        assertThatThrownBy(() -> commandService.adminDelete(UUID.randomUUID()))
                .isInstanceOf(GroupNotFoundException.class);
    }

    @Test
    void aPlayerCreatesOneGroupAndHandingItOverDoesNotFreeThePlace() {
        UUID groupId = groupOf(2, List.of());

        assertThatThrownBy(() -> commandService.createGroup("LIMIT Druga", List.of()))
                .satisfies(e -> refusedFor(e, GroupLimitException.Reason.GROUP_CREATION_LIMIT_REACHED, 1));
        GroupLimitsView limits = queryService.limits();
        assertThat(limits.createdGroups()).isEqualTo(1);
        assertThat(limits.canCreateGroup()).isFalse();

        commandService.handOver(groupId, player(2));
        assertThatThrownBy(() -> commandService.createGroup("LIMIT Druga", List.of()))
                .satisfies(e -> refusedFor(e, GroupLimitException.Reason.GROUP_CREATION_LIMIT_REACHED, 1));

        signedInAs(player(2));
        assertThat(queryService.limits().canCreateGroup()).isTrue();
        assertThatCode(() -> commandService.createGroup("LIMIT Własna", List.of())).doesNotThrowAnyException();
    }

    @Test
    void aGroupThatIsGoneFreesThePlace() {
        UUID groupId = groupOf(1, List.of());

        commandService.leave(groupId);

        assertThat(queryService.limits().canCreateGroup()).isTrue();
        assertThatCode(() -> commandService.createGroup("LIMIT Od nowa", List.of())).doesNotThrowAnyException();
    }

    @Test
    void aDeletedAccountLeavesNoTraceAsTheCreator() {
        UUID groupId = groupOf(2, List.of());

        commandService.forgetMember(player(1));

        assertThat(jdbcTemplate.queryForObject("select created_by from groups where id = ?", UUID.class, groupId))
                .isNull();
    }

    @Test
    void theLimitsAreReadable() {
        signedInAs(player(1));

        GroupLimitsView limits = queryService.limits();

        assertThat(limits.memberLimit()).isEqualTo(10);
        assertThat(limits.competitionLimit()).isEqualTo(3);
        assertThat(limits.createdGroupLimit()).isEqualTo(1);
        assertThat(limits.createdGroups()).isZero();
        assertThat(limits.canCreateGroup()).isTrue();
        assertThat(limits.wrongCodeLimit()).isEqualTo(10);
        assertThat(limits.wrongCodeLockSeconds()).isEqualTo(900);
    }

    @Test
    void tenWrongCodesInARowLockEvenTheRightOne() {
        String code = inviteCode(groupOf(1, List.of()));
        signedInAs(player(2));

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThatThrownBy(() -> commandService.joinByCode("WRONG234"))
                    .isInstanceOf(InvalidInviteCodeException.class);
            assertThatThrownBy(() -> queryService.invitation("WRONG234", null))
                    .isInstanceOf(InvalidInviteCodeException.class);
        }

        assertThatThrownBy(() -> queryService.invitation(code, null))
                .isInstanceOfSatisfying(TooManyWrongCodesException.class, e -> {
                    assertThat(e.limit()).isEqualTo(10);
                    assertThat(e.retryAfter()).isPositive().isLessThanOrEqualTo(Duration.ofMinutes(15));
                });
        assertThatThrownBy(() -> commandService.joinByCode(code)).isInstanceOf(TooManyWrongCodesException.class);
    }

    @Test
    void aRightCodeStartsTheCountAgain() {
        String code = inviteCode(groupOf(1, List.of()));
        signedInAs(player(2));

        for (int attempt = 1; attempt <= 9; attempt++) {
            assertThatThrownBy(() -> queryService.invitation("WRONG234", null))
                    .isInstanceOf(InvalidInviteCodeException.class);
        }
        queryService.invitation(code, null);
        for (int attempt = 1; attempt <= 9; attempt++) {
            assertThatThrownBy(() -> queryService.invitation("WRONG234", null))
                    .isInstanceOf(InvalidInviteCodeException.class);
        }

        assertThat(commandService.joinByCode(code).alreadyMember()).isFalse();
    }

    private static Boolean get(Future<Boolean> result) throws InterruptedException {
        try {
            return result.get();
        } catch (ExecutionException e) {
            throw new AssertionError(e.getCause());
        }
    }
}
