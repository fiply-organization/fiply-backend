package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import com.fiply.groups.internal.domain.MemberRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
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
import static org.assertj.core.api.Assertions.tuple;

@IntegrationTest
@Sql({"/db/group-crud-seed.sql", "/db/group-limits-seed.sql"})
class AdminGroupIntegrationTest {

    private static final UUID OWNER = UUID.fromString("92e00000-0000-0000-0000-000000000001");
    private static final UUID FRIEND = UUID.fromString("92e00000-0000-0000-0000-000000000002");
    private static final UUID OUTSIDER = UUID.fromString("92e00000-0000-0000-0000-000000000003");
    private static final long LEAGUE = 979001L;

    @Autowired
    GroupCommandService commandService;

    @Autowired
    GroupQueryService queryService;

    @Autowired
    AdminGroupService adminGroupService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from group_leagues where group_id in (select id from groups where name like 'ADM %')");
        jdbcTemplate.update("delete from group_members where group_id in (select id from groups where name like 'ADM %')");
        jdbcTemplate.update("delete from groups where name like 'ADM %'");
    }

    private void signedInAs(UUID userId) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
    }

    private UUID groupWithAFriend(String name) {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup(name, List.of(LEAGUE));
        String code = jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);
        signedInAs(FRIEND);
        commandService.joinByCode(code);
        SecurityContextHolder.clearContext();
        return groupId;
    }

    @Test
    void groupsAreFoundByNameCodeAndMember() {
        UUID groupId = groupWithAFriend("ADM Biuro Zielone");
        String code = jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);

        AdminGroupPage byName = adminGroupService.search(AdminGroupFilter.matching("biuro ziel", null), 0, 50);
        assertThat(byName.total()).isEqualTo(1);
        AdminGroupPage.Row row = byName.groups().getFirst();
        assertThat(row.id()).isEqualTo(groupId);
        assertThat(row.memberCount()).isEqualTo(2);
        assertThat(row.ownerId()).isEqualTo(OWNER);
        assertThat(row.ownerLogin()).isEqualTo("owner");
        assertThat(row.leagueApiIds()).containsExactly(LEAGUE);

        assertThat(adminGroupService.search(AdminGroupFilter.matching(code.toLowerCase(), null), 0, 50).groups())
                .extracting(AdminGroupPage.Row::id).containsExactly(groupId);
        assertThat(adminGroupService.search(AdminGroupFilter.matching(null, FRIEND), 0, 50).groups())
                .extracting(AdminGroupPage.Row::id).contains(groupId);
        assertThat(adminGroupService.search(AdminGroupFilter.matching(null, OUTSIDER), 0, 50).groups())
                .extracting(AdminGroupPage.Row::id).doesNotContain(groupId);
    }

    @Test
    void groupsAreSortedAndFilteredByMembersAndCompetition() {
        UUID pair = groupWithAFriend("ADM Lista b");
        UUID solo = UUID.randomUUID();
        jdbcTemplate.update("insert into groups (id, name, invite_code, created_at) values (?, 'ADM Lista A', ?, now())",
                solo, solo.toString().substring(0, 16));
        jdbcTemplate.update("insert into group_members (group_id, user_id, role, joined_at) values (?, ?, 'OWNER', now())",
                solo, OUTSIDER);

        assertThat(found(null, null, null, null, AdminGroupSort.NAME, null)).containsExactly(solo, pair);
        assertThat(found(null, null, null, null, AdminGroupSort.NAME, Sort.Direction.DESC)).containsExactly(pair, solo);
        assertThat(found(null, null, null, null, AdminGroupSort.MEMBERS, null)).containsExactly(pair, solo);
        assertThat(found(null, 2, null, null, AdminGroupSort.CREATED, null)).containsExactly(pair);
        assertThat(found(null, null, 1, null, AdminGroupSort.CREATED, null)).containsExactly(solo);
        assertThat(found(null, null, null, false, AdminGroupSort.CREATED, null)).containsExactly(solo);
        assertThat(found(null, null, null, true, AdminGroupSort.CREATED, null)).containsExactly(pair);
        assertThat(found(LEAGUE, null, null, null, AdminGroupSort.CREATED, null)).containsExactly(pair);
    }

    private List<UUID> found(Long league, Integer min, Integer max, Boolean playing, AdminGroupSort sort,
                             Sort.Direction direction) {
        return adminGroupService.search(new AdminGroupFilter("ADM Lista", null, league, min, max, playing, sort,
                direction), 0, 50).groups().stream().map(AdminGroupPage.Row::id).toList();
    }

    @Test
    void anAdminReadsAGroupWithoutBeingInIt() {
        UUID groupId = groupWithAFriend("ADM Podgląd");
        signedInAs(OUTSIDER);

        AdminGroupView view = queryService.adminDetail(groupId);

        assertThat(view.members()).extracting(GroupDetail.Member::userId).containsExactly(OWNER, FRIEND);
        assertThat(view.leagueApiIds()).containsExactly(LEAGUE);
        assertThat(view.memberLimit()).isEqualTo(GroupLimits.MEMBERS);
        assertThatThrownBy(() -> queryService.adminDetail(UUID.randomUUID()))
                .isInstanceOf(GroupNotFoundException.class);
    }

    @Test
    void aGroupsOwnMemberLimitIsTheOneEveryViewReportsAndJoiningObeys() {
        UUID groupId = groupWithAFriend("ADM Limity");
        String code = jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);

        commandService.adminSetLimits(groupId, 2, 7);

        AdminGroupView admin = queryService.adminDetail(groupId);
        assertThat(admin.memberLimit()).isEqualTo(2);
        assertThat(admin.competitionLimit()).isEqualTo(7);
        assertThat(admin.memberLimitOverride()).isEqualTo(2);
        signedInAs(OWNER);
        assertThat(queryService.detail(groupId).memberLimit())
                .as("the owner's own view of the group reports the limit in force, not the standard one")
                .isEqualTo(2);
        signedInAs(OUTSIDER);
        GroupInvitation invitation = queryService.invitation(code, null);
        assertThat(invitation.full()).isTrue();
        assertThat(invitation.memberLimit())
                .as("the invite link shows the group's own limit, so the app can draw x/limit")
                .isEqualTo(2);
        assertThatThrownBy(() -> commandService.joinByCode(code))
                .isInstanceOfSatisfying(GroupLimitException.class, e -> {
                    assertThat(e.reason()).isEqualTo(GroupLimitException.Reason.GROUP_FULL);
                    assertThat(e.limit()).isEqualTo(2);
                });

        commandService.adminSetLimits(groupId, null, null);

        AdminGroupView reset = queryService.adminDetail(groupId);
        assertThat(reset.memberLimit()).isEqualTo(GroupLimits.MEMBERS);
        assertThat(reset.memberLimitOverride()).isNull();
        signedInAs(OUTSIDER);
        commandService.joinByCode(code);
        assertThat(queryService.adminDetail(groupId).members()).hasSize(3);
    }

    @Test
    void aLimitBelowWhatTheGroupHasRemovesNobody() {
        UUID groupId = groupWithAFriend("ADM Ponad limitem");

        commandService.adminSetLimits(groupId, 1, 1);

        assertThat(queryService.adminDetail(groupId).members())
                .as("a lower limit only stops growth, the same rule the standard limits follow")
                .hasSize(2);
        assertThat(queryService.adminDetail(groupId).leagueApiIds()).containsExactly(LEAGUE);
    }

    @Test
    void anAdminMakesAMemberTheOwnerAndTheOldOwnerStays() {
        UUID groupId = groupWithAFriend("ADM Przekazanie");

        commandService.adminHandOver(groupId, FRIEND);
        commandService.adminHandOver(groupId, FRIEND);

        assertThat(queryService.adminDetail(groupId).members())
                .extracting(GroupDetail.Member::userId, GroupDetail.Member::role)
                .containsExactlyInAnyOrder(
                        tuple(FRIEND, MemberRole.OWNER),
                        tuple(OWNER, MemberRole.MEMBER));
        assertThatThrownBy(() -> commandService.adminHandOver(groupId, OUTSIDER))
                .isInstanceOf(InvalidGroupException.class);
    }

    @Test
    void anAdminGivesAGroupANewInviteCodeAndTheOldOneStopsWorking() {
        UUID groupId = groupWithAFriend("ADM Nowy kod");
        String old = jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);

        String fresh = commandService.adminRotateInviteCode(groupId);

        assertThat(fresh).isNotEqualTo(old);
        assertThat(queryService.adminDetail(groupId).inviteCode()).isEqualTo(fresh);
        signedInAs(OUTSIDER);
        assertThatThrownBy(() -> commandService.joinByCode(old)).isInstanceOf(InvalidInviteCodeException.class);
    }

    @Test
    void statsCountTheGroupsAndTheirCompetitions() {
        groupWithAFriend("ADM Statystyki");

        AdminGroupStats stats = adminGroupService.stats();

        assertThat(stats.groups()).isPositive();
        assertThat(stats.playersInGroups()).isGreaterThanOrEqualTo(2);
        assertThat(stats.topCompetitions()).extracting(AdminGroupStats.Competition::leagueApiId).contains(LEAGUE);
    }
}
