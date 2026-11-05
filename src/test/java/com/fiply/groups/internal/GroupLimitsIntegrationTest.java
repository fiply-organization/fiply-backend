package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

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

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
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
    void theEleventhPlayerIsTurnedAway() {
        UUID groupId = groupOf(10, List.of());
        String code = inviteCode(groupId);

        signedInAs(player(11));
        assertThat(queryService.invitation(code, null).full()).isTrue();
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

    private static Boolean get(Future<Boolean> result) throws InterruptedException {
        try {
            return result.get();
        } catch (ExecutionException e) {
            throw new AssertionError(e.getCause());
        }
    }
}
