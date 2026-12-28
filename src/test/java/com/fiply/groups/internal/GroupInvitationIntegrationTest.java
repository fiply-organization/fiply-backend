package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import com.fiply.shared.StatsGrain;
import com.fiply.shared.events.PlayerBlockedEvent;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

@IntegrationTest
@Sql("/db/group-invitations-seed.sql")
class GroupInvitationIntegrationTest {

    private static final UUID OWNER = player(1);
    private static final UUID MEMBER = player(2);
    private static final UUID INVITEE = player(3);
    private static final UUID OUTSIDER = player(4);
    private static final UUID NAMELESS = player(99);

    @Autowired
    GroupCommandService commandService;

    @Autowired
    GroupQueryService queryService;

    @Autowired
    AdminInvitationSeriesService invitationSeriesService;

    @Autowired
    GroupInviters inviters;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    Clock clock;

    @Autowired
    PlayerBlockedListener playerBlockedListener;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        redis.delete(redis.keys("groups:invites:*"));
        jdbcTemplate.update("delete from group_inviters where user_id::text like 'b1e%'");
        jdbcTemplate.update("delete from group_invitations where group_id in (select id from groups where name like 'INVITE %')");
        jdbcTemplate.update("delete from group_members where group_id in (select id from groups where name like 'INVITE %')");
        jdbcTemplate.update("delete from groups where name like 'INVITE %'");
        jdbcTemplate.update("delete from player_blocks where blocker_id::text like 'b1e%' or blocked_id::text like 'b1e%'");
    }

    private static UUID player(int number) {
        return UUID.fromString("b1e00000-0000-0000-0000-%012d".formatted(number));
    }

    private void signedInAs(UUID userId) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
    }

    private UUID groupWithOwnerAndMember() {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup("INVITE Ekipa", List.of());
        signedInAs(MEMBER);
        commandService.joinByCode(jdbcTemplate.queryForObject(
                "select invite_code from groups where id = ?", String.class, groupId));
        return groupId;
    }

    private void addStrangers(UUID groupId, int count) {
        for (int i = 0; i < count; i++) {
            jdbcTemplate.update("insert into group_members (group_id, user_id, role, joined_at) values (?, ?, 'MEMBER', now())",
                    groupId, UUID.randomUUID());
        }
    }

    private void putInOtherGroups(UUID userId, int count) {
        for (int i = 0; i < count; i++) {
            UUID groupId = UUID.randomUUID();
            jdbcTemplate.update("insert into groups (id, name, invite_code, created_at) values (?, ?, ?, now())",
                    groupId, "INVITE filler " + i, groupId.toString().substring(0, 16));
            jdbcTemplate.update("insert into group_members (group_id, user_id, role, joined_at) values (?, ?, 'OWNER', now())",
                    groupId, userId);
        }
    }

    private Integer waitingCount(UUID groupId, UUID inviteeId) {
        return jdbcTemplate.queryForObject("select count(*) from group_invitations where group_id = ? and invitee_id = ?",
                Integer.class, groupId, inviteeId);
    }

    private static void refusedWith(Throwable thrown, InvitationConflictException.Reason reason) {
        assertThat(thrown).isInstanceOfSatisfying(InvitationConflictException.class,
                e -> assertThat(e.reason()).isEqualTo(reason));
    }

    private static void refusedFor(Throwable thrown, GroupLimitException.Reason reason, int limit) {
        assertThat(thrown).isInstanceOfSatisfying(GroupLimitException.class, e -> {
            assertThat(e.reason()).isEqualTo(reason);
            assertThat(e.limit()).isEqualTo(limit);
        });
    }

    @Test
    void anInviterIsRememberedAfterTheAnswer_andForgottenWithTheAccount() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);
        signedInAs(INVITEE);
        commandService.declineInvitation(groupId);

        assertThat(inviters.firstInvitedAt(MEMBER)).isPresent();
        assertThat(inviters.firstInvitedAt(OWNER)).isEmpty();

        commandService.forgetMember(MEMBER);

        assertThat(inviters.firstInvitedAt(MEMBER)).isEmpty();
    }

    @Test
    void aSharedLinkCountsOnceSomebodyElseOpensIt() {
        UUID groupId = groupWithOwnerAndMember();
        String code = jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);
        String token = jdbcTemplate.queryForObject(
                "select share_token from group_members where group_id = ? and user_id = ?", String.class, groupId, MEMBER);
        signedInAs(MEMBER);
        queryService.invitation(code, token);
        signedInAs(OUTSIDER);
        queryService.invitation(code, null);

        assertThat(inviters.firstInvitedAt(MEMBER)).isEmpty();

        queryService.invitation(code, token);

        assertThat(inviters.firstInvitedAt(MEMBER)).isPresent();
    }

    @Test
    void everyWayAnInvitationEndsIsCounted() {
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of("Europe/Warsaw")));
        jdbcTemplate.update("delete from group_entry_events");
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(OWNER);
        commandService.invite(groupId, INVITEE);
        commandService.cancelInvitation(groupId, INVITEE);
        commandService.cancelInvitation(groupId, INVITEE);
        commandService.invite(groupId, INVITEE);
        signedInAs(INVITEE);
        commandService.declineInvitation(groupId);
        commandService.declineInvitation(groupId);
        signedInAs(OWNER);
        commandService.invite(groupId, INVITEE);
        commandService.invite(groupId, OUTSIDER);
        signedInAs(INVITEE);
        commandService.acceptInvitation(groupId);
        signedInAs(OUTSIDER);
        commandService.joinByCode(jdbcTemplate.queryForObject(
                "select invite_code from groups where id = ?", String.class, groupId));

        AdminInvitationSeries series = invitationSeriesService.series(today, today, StatsGrain.DAY);

        assertThat(series.countedFrom()).isNotNull();
        assertThat(series.days()).singleElement().satisfies(day -> {
            assertThat(day.sent()).isEqualTo(4);
            assertThat(day.withdrawn()).isEqualTo(1);
            assertThat(day.declined()).isEqualTo(1);
            assertThat(day.accepted()).as("an invited player who used the code still came from the invitation").isEqualTo(2);
            assertThat(day.joinedByCode()).as("the member who had no invitation").isEqualTo(1);
        });
    }

    @Test
    void aRemovedMembersInvitationsGoWithThem() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);

        signedInAs(OWNER);
        commandService.removeMember(groupId, MEMBER);

        assertThat(waitingCount(groupId, INVITEE))
                .as("a player the owner removed must not walk back in through invitations they sent")
                .isZero();
        signedInAs(INVITEE);
        assertThatThrownBy(() -> commandService.acceptInvitation(groupId))
                .isInstanceOf(InvitationNotFoundException.class);
    }

    @Test
    void aMemberWhoLeavesTakesTheirInvitationsAlong() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);

        commandService.leave(groupId);

        assertThat(waitingCount(groupId, INVITEE)).isZero();
    }

    @Test
    void anAdminRemovingAMemberAlsoDropsTheirInvitations() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);

        commandService.adminRemoveMember(groupId, MEMBER);

        assertThat(waitingCount(groupId, INVITEE)).isZero();
    }

    @Test
    void anyMemberInvitesAndTheInviteeJoinsByAccepting() {
        UUID groupId = groupWithOwnerAndMember();

        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);

        signedInAs(OWNER);
        assertThat(queryService.inviteOptions(INVITEE)).singleElement().satisfies(option -> {
            assertThat(option.groupId()).isEqualTo(groupId);
            assertThat(option.memberCount()).isEqualTo(2);
            assertThat(option.memberLimit()).isEqualTo(GroupLimits.MEMBERS);
            assertThat(option.full()).isFalse();
            assertThat(option.state()).isEqualTo(GroupInviteOption.State.INVITED);
        });
        assertThat(queryService.inviteOptions(OUTSIDER)).singleElement()
                .extracting(GroupInviteOption::state).isEqualTo(GroupInviteOption.State.INVITABLE);
        assertThat(queryService.inviteOptions(MEMBER)).singleElement()
                .extracting(GroupInviteOption::state).isEqualTo(GroupInviteOption.State.MEMBER);

        signedInAs(INVITEE);
        assertThat(queryService.waitingInvitations()).singleElement().satisfies(invitation -> {
            assertThat(invitation.groupId()).isEqualTo(groupId);
            assertThat(invitation.name()).isEqualTo("INVITE Ekipa");
            assertThat(invitation.memberCount()).isEqualTo(2);
            assertThat(invitation.invitedBy().userId()).isEqualTo(MEMBER);
            assertThat(invitation.invitedBy().login()).isEqualTo("invites2");
            assertThat(invitation.memberPreview()).extracting(preview -> preview.userId())
                    .containsExactly(OWNER, MEMBER);
        });

        JoinOutcome outcome = commandService.acceptInvitation(groupId);

        assertThat(outcome.groupId()).isEqualTo(groupId);
        assertThat(queryService.detail(groupId).members()).extracting(GroupDetail.Member::userId).contains(INVITEE);
        assertThat(queryService.waitingInvitations()).isEmpty();
        assertThat(waitingCount(groupId, INVITEE)).isZero();
    }

    @Test
    void anInvitationIsRefusedWithAReasonTheAppCanTell() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(OWNER);

        refusedWith(catchThrowable(() -> commandService.invite(groupId, MEMBER)),
                InvitationConflictException.Reason.ALREADY_MEMBER);
        assertThatThrownBy(() -> commandService.invite(groupId, NAMELESS)).isInstanceOf(UnknownPlayerException.class);
        assertThatThrownBy(() -> commandService.invite(groupId, UUID.randomUUID()))
                .isInstanceOf(UnknownPlayerException.class);

        commandService.invite(groupId, INVITEE);
        signedInAs(MEMBER);
        refusedWith(catchThrowable(() -> commandService.invite(groupId, INVITEE)),
                InvitationConflictException.Reason.ALREADY_INVITED);

        signedInAs(OUTSIDER);
        assertThatThrownBy(() -> commandService.invite(groupId, INVITEE)).isInstanceOf(GroupNotFoundException.class);
    }

    @Test
    void aFullGroupCannotInviteAndItsInvitationWaitsForRoom() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(OWNER);
        commandService.invite(groupId, INVITEE);
        addStrangers(groupId, GroupLimits.MEMBERS - 2);

        refusedFor(catchThrowable(() -> commandService.invite(groupId, OUTSIDER)),
                GroupLimitException.Reason.GROUP_FULL, GroupLimits.MEMBERS);
        assertThat(queryService.inviteOptions(OUTSIDER)).singleElement()
                .satisfies(option -> assertThat(option.full()).isTrue());

        signedInAs(INVITEE);
        refusedFor(catchThrowable(() -> commandService.acceptInvitation(groupId)),
                GroupLimitException.Reason.GROUP_FULL, GroupLimits.MEMBERS);
        assertThat(waitingCount(groupId, INVITEE)).isOne();
    }

    @Test
    void aPlayerInAsManyGroupsAsAllowedCannotBeInvited() {
        UUID groupId = groupWithOwnerAndMember();
        putInOtherGroups(INVITEE, GroupLimits.JOINED_GROUPS);
        signedInAs(OWNER);

        refusedFor(catchThrowable(() -> commandService.invite(groupId, INVITEE)),
                GroupLimitException.Reason.INVITEE_GROUP_LIMIT_REACHED, GroupLimits.JOINED_GROUPS);
    }

    @Test
    void theDailyBudgetStopsTheNextInvitation() {
        UUID groupId = groupWithOwnerAndMember();
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        redis.opsForValue().set("groups:invites:" + OWNER + ":" + today, String.valueOf(GroupLimits.DAILY_INVITES));
        signedInAs(OWNER);

        assertThatThrownBy(() -> commandService.invite(groupId, INVITEE))
                .isInstanceOfSatisfying(GroupInviteLimitException.class, e -> {
                    assertThat(e.limit()).isEqualTo(GroupLimits.DAILY_INVITES);
                    assertThat(e.retryAfter()).isPositive();
                });
        assertThat(waitingCount(groupId, INVITEE)).isZero();
    }

    @Test
    void onlyTheSenderTakesAnInvitationBackAndAnAcceptedOneSaysSo() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);

        signedInAs(OWNER);
        commandService.cancelInvitation(groupId, INVITEE);
        assertThat(waitingCount(groupId, INVITEE)).isOne();

        signedInAs(MEMBER);
        commandService.cancelInvitation(groupId, INVITEE);
        assertThat(waitingCount(groupId, INVITEE)).isZero();
        assertThatCode(() -> commandService.cancelInvitation(groupId, INVITEE)).doesNotThrowAnyException();

        commandService.invite(groupId, INVITEE);
        signedInAs(INVITEE);
        commandService.acceptInvitation(groupId);
        signedInAs(MEMBER);
        refusedWith(catchThrowable(() -> commandService.cancelInvitation(groupId, INVITEE)),
                InvitationConflictException.Reason.ALREADY_MEMBER);
    }

    @Test
    void decliningOrJoiningByCodeClearsTheInvitation() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(OWNER);
        commandService.invite(groupId, INVITEE);
        commandService.invite(groupId, OUTSIDER);

        signedInAs(INVITEE);
        commandService.declineInvitation(groupId);
        assertThat(waitingCount(groupId, INVITEE)).isZero();
        assertThatThrownBy(() -> commandService.acceptInvitation(groupId))
                .isInstanceOf(InvitationNotFoundException.class);

        signedInAs(OUTSIDER);
        commandService.joinByCode(jdbcTemplate.queryForObject(
                "select invite_code from groups where id = ?", String.class, groupId));
        assertThat(waitingCount(groupId, OUTSIDER)).isZero();
    }

    @Test
    void aDeletedAccountTakesItsInvitationsWithIt() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);
        commandService.invite(groupId, OUTSIDER);

        commandService.forgetMember(MEMBER);
        commandService.forgetMember(INVITEE);

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from group_invitations where group_id = ?", Integer.class, groupId)).isZero();
    }

    @Test
    void aGroupThatDisappearsTakesItsInvitationsWithIt() {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup("INVITE Solo", List.of());
        commandService.invite(groupId, INVITEE);

        commandService.leave(groupId);

        assertThat(waitingCount(groupId, INVITEE)).isZero();
        signedInAs(INVITEE);
        assertThat(queryService.waitingInvitations()).isEmpty();
    }

    @Test
    void aBlockStopsGroupInvitationsBothWaysAndHidesTheBlockerFromTheBlocked() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(INVITEE);
        UUID inviteesGroupId = commandService.createGroup("INVITE Inna", List.of());
        block(OWNER, INVITEE);

        signedInAs(OWNER);
        refusedWith(catchThrowable(() -> commandService.invite(groupId, INVITEE)),
                InvitationConflictException.Reason.PLAYER_BLOCKED);
        refusedWith(catchThrowable(() -> queryService.inviteOptions(INVITEE)),
                InvitationConflictException.Reason.PLAYER_BLOCKED);

        signedInAs(INVITEE);
        assertThatThrownBy(() -> commandService.invite(inviteesGroupId, OWNER))
                .as("the blocked player hears what an unknown id would")
                .isInstanceOf(UnknownPlayerException.class);
        assertThatThrownBy(() -> queryService.inviteOptions(OWNER)).isInstanceOf(UnknownPlayerException.class);

        signedInAs(MEMBER);
        commandService.invite(groupId, INVITEE);
        assertThat(waitingCount(groupId, INVITEE)).isEqualTo(1);

        jdbcTemplate.update("delete from player_blocks where blocker_id = ?", OWNER);
        signedInAs(INVITEE);
        commandService.invite(inviteesGroupId, OWNER);
        assertThat(waitingCount(inviteesGroupId, OWNER)).isEqualTo(1);
    }

    @Test
    void blockingTakesBackTheGroupInvitationsBetweenThePairOnly() {
        UUID groupId = groupWithOwnerAndMember();
        signedInAs(OWNER);
        commandService.invite(groupId, INVITEE);
        signedInAs(MEMBER);
        commandService.invite(groupId, OUTSIDER);
        signedInAs(INVITEE);
        UUID inviteesGroupId = commandService.createGroup("INVITE Inna", List.of());
        commandService.invite(inviteesGroupId, OWNER);

        PlayerBlockedEvent event = new PlayerBlockedEvent(INVITEE, OWNER, OffsetDateTime.now());
        playerBlockedListener.onPlayerBlocked(event);
        playerBlockedListener.onPlayerBlocked(event);

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(waitingCount(groupId, INVITEE)).isZero();
            assertThat(waitingCount(inviteesGroupId, OWNER)).isZero();
        });
        assertThat(waitingCount(groupId, OUTSIDER)).isEqualTo(1);
    }

    private void block(UUID blockerId, UUID blockedId) {
        jdbcTemplate.update("insert into player_blocks (id, blocker_id, blocked_id, blocked_at) "
                + "values (gen_random_uuid(), ?, ?, now())", blockerId, blockedId);
    }
}
