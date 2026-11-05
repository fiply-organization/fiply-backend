package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import com.fiply.groups.GroupInfo;
import com.fiply.groups.GroupMemberPreview;
import com.fiply.groups.GroupRef;
import com.fiply.groups.GroupMemberPreview;
import com.fiply.groups.GroupsApi;
import com.fiply.groups.internal.domain.MemberRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql({"/db/group-crud-seed.sql", "/db/group-seasons-seed.sql"})
class GroupLifecycleIntegrationTest {

    private static final UUID OWNER = UUID.fromString("92e00000-0000-0000-0000-000000000001");
    private static final UUID FRIEND = UUID.fromString("92e00000-0000-0000-0000-000000000002");
    private static final UUID OUTSIDER = UUID.fromString("92e00000-0000-0000-0000-000000000003");

    @Autowired
    GroupCommandService commandService;

    @Autowired
    GroupQueryService queryService;

    @Autowired
    GroupsApi groupsApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("update users set login_generated = false where id = ?", OUTSIDER);
        jdbcTemplate.update("delete from group_leagues where group_id in (select id from groups where name like 'IT %')");
        jdbcTemplate.update("delete from group_members where group_id in (select id from groups where name like 'IT %')");
        jdbcTemplate.update("delete from groups where name like 'IT %'");
    }

    private void signedInAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private String inviteCodeOf(UUID groupId) {
        return jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);
    }

    private void joinWithTheCode(UUID groupId) {
        commandService.joinByCode(inviteCodeOf(groupId));
    }

    private UUID groupOwnedByOwner() {
        signedInAs(OWNER);
        return commandService.createGroup("IT Ekipa", List.of(975001L, 975002L));
    }

    @Test
    void aPlayerStillOnTheGeneratedNicknameCannotJoinOrCreateAGroup() {
        UUID groupId = groupOwnedByOwner();
        String code = inviteCodeOf(groupId);
        jdbcTemplate.update("update users set login_generated = true where id = ?", OUTSIDER);
        signedInAs(OUTSIDER);

        assertThatThrownBy(() -> commandService.joinByCode(code))
                .as("the nickname made from the e-mail address would show in the group's standing")
                .isInstanceOf(NicknameRequiredException.class);
        assertThatThrownBy(() -> commandService.createGroup("IT Hidden", List.of()))
                .isInstanceOf(NicknameRequiredException.class);
        signedInAs(OWNER);
        assertThat(queryService.detail(groupId).members()).hasSize(1);
    }

    @Test
    void creatingAGroupMakesTheCreatorItsOwner() {
        UUID groupId = groupOwnedByOwner();

        GroupDetail detail = queryService.detail(groupId);
        assertThat(detail.name()).isEqualTo("IT Ekipa");
        assertThat(detail.iAmOwner()).isTrue();
        assertThat(detail.leagueApiIds()).containsExactly(975001L, 975002L);
        assertThat(detail.members()).singleElement()
                .satisfies(member -> {
                    assertThat(member.userId()).isEqualTo(OWNER);
                    assertThat(member.role()).isEqualTo(MemberRole.OWNER);
                    assertThat(member.login()).isEqualTo("owner");
                });
    }

    @Test
    void theGroupsAPlayerBetsInAreTheOnesTrackingThatCompetition() {
        UUID groupId = groupOwnedByOwner();

        assertThat(groupsApi.groupsForUserAndLeague(OWNER, 975001L))
                .contains(new GroupRef(groupId, "IT Ekipa"));
        assertThat(groupsApi.groupsForUserAndLeague(OWNER, 9999L))
                .extracting(GroupRef::id)
                .doesNotContain(groupId);
    }

    @Test
    void aStrangerSeesNothingUntilTheyJoin() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(OUTSIDER);

        assertThatThrownBy(() -> queryService.detail(groupId)).isInstanceOf(GroupNotFoundException.class);

        joinWithTheCode(groupId);
        assertThat(queryService.detail(groupId).members()).hasSize(2);
        assertThat(queryService.detail(groupId).iAmOwner()).isFalse();
    }

    @Test
    void aGroupCardKnowsHowManyPlayAndWhoToPutOnTheAvatars() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        signedInAs(OWNER);

        GroupInfo card = groupsApi.userGroups(OWNER).stream()
                .filter(group -> group.id().equals(groupId))
                .findFirst()
                .orElseThrow();

        assertThat(card.memberCount()).isEqualTo(2);
        assertThat(card.memberPreview()).extracting(GroupMemberPreview::login)
                .as("oldest members first, so the avatars do not dance between refreshes")
                .containsExactly("owner", "friend");
        assertThat(card.myRank())
                .as("nobody in a group this fresh has scored, and first place among zeros is not a position")
                .isNull();
    }

    @Test
    void removingSomebodyRotatesTheCodeSoTheyCannotWalkBackIn() {
        UUID groupId = groupOwnedByOwner();
        String oldCode = inviteCodeOf(groupId);
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        signedInAs(OWNER);

        commandService.removeMember(groupId, FRIEND);

        assertThat(inviteCodeOf(groupId))
                .as("a group id cannot be taken back, which is the whole reason the code exists")
                .isNotEqualTo(oldCode);
        signedInAs(FRIEND);
        assertThatThrownBy(() -> commandService.joinByCode(oldCode))
                .isInstanceOf(InvalidInviteCodeException.class);
    }

    @Test
    void anInvitationShowsTheGroupWithoutLettingTheCallerIn() {
        UUID groupId = groupOwnedByOwner();
        String code = inviteCodeOf(groupId);
        List<Long> leagues = queryService.detail(groupId).leagueApiIds();
        signedInAs(FRIEND);

        GroupInvitation invitation = queryService.invitation(code.toLowerCase(), null);

        assertThat(invitation.groupId()).isEqualTo(groupId);
        assertThat(invitation.name()).isEqualTo("IT Ekipa");
        assertThat(invitation.memberCount()).isEqualTo(1);
        assertThat(invitation.leagueApiIds()).isEqualTo(leagues).isNotEmpty();
        assertThat(invitation.alreadyMember()).isFalse();
        assertThatThrownBy(() -> queryService.detail(groupId)).as("reading the invitation joins nobody")
                .isInstanceOf(GroupNotFoundException.class);

        joinWithTheCode(groupId);

        assertThat(queryService.invitation(code, null).alreadyMember()).isTrue();
        assertThat(queryService.invitation(code, null).memberCount()).isEqualTo(2);
    }

    @Test
    void anInvitationShowsTheFirstMembersAndWhoSharedTheLink() {
        UUID groupId = groupOwnedByOwner();
        String code = inviteCodeOf(groupId);
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        String friendsToken = queryService.detail(groupId).shareToken();
        signedInAs(OWNER);
        String ownersToken = queryService.detail(groupId).shareToken();
        signedInAs(OUTSIDER);

        GroupInvitation invitation = queryService.invitation(code, friendsToken);

        assertThat(invitation.memberPreview()).extracting(GroupMemberPreview::userId).containsExactly(OWNER, FRIEND);
        assertThat(invitation.memberPreview()).extracting(GroupMemberPreview::login).containsExactly("owner", "friend");
        assertThat(invitation.invitedBy()).isNotNull();
        assertThat(invitation.invitedBy().userId()).isEqualTo(FRIEND);
        assertThat(invitation.invitedBy().login()).isEqualTo("friend");
        assertThat(ownersToken).as("every member shares their own link").isNotEqualTo(friendsToken);
        assertThat(queryService.invitation(code, null).invitedBy()).isNull();
        assertThat(queryService.invitation(code, "NOTATOKEN").invitedBy()).as("a forged token names nobody")
                .isNull();

        signedInAs(FRIEND);
        commandService.leave(groupId);
        signedInAs(OUTSIDER);

        assertThat(queryService.invitation(code, friendsToken).invitedBy())
                .as("somebody who has left no longer invites anyone")
                .isNull();
    }

    @Test
    void anInvitationWithAReplacedCodeLeadsNowhere() {
        UUID groupId = groupOwnedByOwner();
        String oldCode = inviteCodeOf(groupId);
        commandService.rotateInviteCode(groupId);
        signedInAs(FRIEND);

        assertThatThrownBy(() -> queryService.invitation(oldCode, null)).isInstanceOf(InvalidInviteCodeException.class);
    }

    @Test
    void theOwnerCanRotateTheCodeWithoutRemovingAnybody() {
        UUID groupId = groupOwnedByOwner();
        String oldCode = inviteCodeOf(groupId);

        String rotated = commandService.rotateInviteCode(groupId);

        assertThat(rotated).isNotEqualTo(oldCode);
        signedInAs(OUTSIDER);
        assertThatThrownBy(() -> commandService.joinByCode(oldCode))
                .isInstanceOf(InvalidInviteCodeException.class);
        commandService.joinByCode(rotated);
        assertThat(queryService.detail(groupId).members()).hasSize(2);
    }

    @Test
    void theCodeIsForgivingAboutEverythingThatIsNotACharacterOfIt() {
        UUID groupId = groupOwnedByOwner();
        String code = inviteCodeOf(groupId);
        String lowercase = code.toLowerCase(java.util.Locale.ROOT);
        signedInAs(FRIEND);

        List<String> asPeopleTypeIt = List.of(
                code,
                lowercase,
                "  " + lowercase + " ",
                code.substring(0, 4) + " " + code.substring(4),
                code.substring(0, 4) + "-" + code.substring(4),
                lowercase.substring(0, 4) + "–" + lowercase.substring(4));

        for (String typed : asPeopleTypeIt) {
            commandService.joinByCode(typed);
        }

        assertThat(queryService.detail(groupId).members())
                .as("the code is the eight characters; spaces and a dash from an old invitation are ignored")
                .hasSize(2);
    }

    @Test
    void aCodeOfTheWrongLengthStillFindsNothing() {
        UUID groupId = groupOwnedByOwner();
        String code = inviteCodeOf(groupId);
        signedInAs(FRIEND);

        assertThatThrownBy(() -> commandService.joinByCode(code + "X"))
                .isInstanceOf(InvalidInviteCodeException.class);
        assertThatThrownBy(() -> commandService.joinByCode(code.substring(0, 6)))
                .isInstanceOf(InvalidInviteCodeException.class);
    }

    @Test
    void joiningTwiceChangesNothingAndSaysSo() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        JoinOutcome first = commandService.joinByCode(inviteCodeOf(groupId));

        JoinOutcome second = commandService.joinByCode(inviteCodeOf(groupId));

        assertThat(queryService.detail(groupId).members()).hasSize(2);
        assertThat(first).isEqualTo(new JoinOutcome(groupId, false));
        assertThat(second)
                .as("the app shows 'you are already in this group' instead of welcoming them again")
                .isEqualTo(new JoinOutcome(groupId, true));
    }

    @Test
    void onlyTheOwnerMayChangeTheGroup() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);

        assertThatThrownBy(() -> commandService.update(groupId, "IT Przejete", null))
                .isInstanceOf(NotGroupOwnerException.class);
    }

    @Test
    void theOwnerCannotWalkAwayAndLeaveTheOthersHeadless() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        signedInAs(OWNER);

        assertThatThrownBy(() -> commandService.leave(groupId))
                .isInstanceOf(OwnerCannotLeaveException.class);

        assertThat(queryService.detail(groupId).members()).hasSize(2);
    }

    @Test
    void theLastPlayerLeavingTakesTheGroupWithThem() {
        UUID groupId = groupOwnedByOwner();

        commandService.leave(groupId);

        assertThatThrownBy(() -> queryService.detail(groupId)).isInstanceOf(GroupNotFoundException.class);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from groups where id = ?", Integer.class, groupId))
                .as("a group cannot be dissolved, so the last one out is the only way it ends")
                .isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from group_leagues where group_id = ?", Integer.class, groupId)).isZero();
    }

    @Test
    void aDeletedOwnerWhoSlippedPastTheCheckPassesTheGroupToTheLongestServingMember() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        signedInAs(OUTSIDER);
        joinWithTheCode(groupId);

        commandService.forgetMember(OWNER);

        signedInAs(FRIEND);
        assertThat(queryService.detail(groupId).iAmOwner())
                .as("somebody joining between the check and the deletion must not leave the group headless")
                .isTrue();
        assertThat(queryService.detail(groupId).members()).hasSize(2);
        assertThat(ownerCount(groupId)).isEqualTo(1);
    }

    @Test
    void handingOverSwapsTheRolesAndSurvivesTheSingleOwnerIndex() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        signedInAs(OWNER);

        commandService.handOver(groupId, FRIEND);

        assertThat(ownerCount(groupId)).as("the partial unique index allows exactly one owner").isEqualTo(1);
        signedInAs(FRIEND);
        assertThat(queryService.detail(groupId).iAmOwner()).isTrue();
        signedInAs(OWNER);
        assertThat(queryService.detail(groupId).iAmOwner()).isFalse();
    }

    @Test
    void theFormerOwnerMayLeaveOnceSomebodyElseTookOver() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        signedInAs(OWNER);
        commandService.handOver(groupId, FRIEND);

        commandService.leave(groupId);

        signedInAs(FRIEND);
        assertThat(queryService.detail(groupId).members()).singleElement()
                .extracting(GroupDetail.Member::userId).isEqualTo(FRIEND);
    }

    @Test
    void handingOverToSomebodyOutsideTheGroupIsRefused() {
        UUID groupId = groupOwnedByOwner();

        assertThatThrownBy(() -> commandService.handOver(groupId, OUTSIDER))
                .isInstanceOf(InvalidGroupException.class);

        assertThat(ownerCount(groupId)).isEqualTo(1);
    }

    @Test
    void replacingCompetitionsSwapsTheWholeSet() {
        UUID groupId = groupOwnedByOwner();

        commandService.update(groupId, "IT Ekipa", List.of(975002L));

        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(975002L);
    }

    @Test
    void renamingWithoutMentioningCompetitionsLeavesThemAlone() {
        UUID groupId = groupOwnedByOwner();
        commandService.update(groupId, "IT Ekipa", List.of(975001L, 975002L));

        commandService.update(groupId, "IT Ekipa z pracy", null);

        assertThat(queryService.detail(groupId).name()).isEqualTo("IT Ekipa z pracy");
        assertThat(queryService.detail(groupId).leagueApiIds())
                .as("a body that never mentions competitions must not wipe them")
                .containsExactlyInAnyOrder(975001L, 975002L);
    }

    @Test
    void updatingWithAnEmptyListDeliberatelyClearsTheCompetitions() {
        UUID groupId = groupOwnedByOwner();
        commandService.update(groupId, "IT Ekipa", List.of(975001L));

        commandService.update(groupId, "IT Ekipa", List.of());

        assertThat(queryService.detail(groupId).leagueApiIds()).isEmpty();
    }

    private Integer ownerCount(UUID groupId) {
        return jdbcTemplate.queryForObject(
                "select count(*) from group_members where group_id = ? and role = 'OWNER'", Integer.class, groupId);
    }

    @Test
    void theOwnerCanRemoveSomebodyFromTheGroup() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);

        signedInAs(OWNER);
        commandService.removeMember(groupId, FRIEND);

        signedInAs(FRIEND);
        assertThatThrownBy(() -> queryService.detail(groupId))
                .as("a removed player stops seeing the group entirely")
                .isInstanceOf(GroupNotFoundException.class);
    }

    @Test
    void onlyTheOwnerMayRemoveAnybody() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);

        assertThatThrownBy(() -> commandService.removeMember(groupId, OWNER))
                .isInstanceOf(NotGroupOwnerException.class);
    }

    @Test
    void theOwnerCannotRemoveThemselvesThisWayEither() {
        UUID groupId = groupOwnedByOwner();

        assertThatThrownBy(() -> commandService.removeMember(groupId, OWNER))
                .as("the way out is leaving, after handing over, so no group is left headless")
                .isInstanceOf(OwnerCannotLeaveException.class);
    }

    @Test
    void removingSomebodyWhoIsNotInTheGroupIsRefused() {
        UUID groupId = groupOwnedByOwner();

        assertThatThrownBy(() -> commandService.removeMember(groupId, OUTSIDER))
                .isInstanceOf(InvalidGroupException.class);
    }
}
