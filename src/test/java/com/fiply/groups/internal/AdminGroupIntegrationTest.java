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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

        AdminGroupPage byName = adminGroupService.search("biuro ziel", null, 0, 50);
        assertThat(byName.total()).isEqualTo(1);
        AdminGroupPage.Row row = byName.groups().getFirst();
        assertThat(row.id()).isEqualTo(groupId);
        assertThat(row.memberCount()).isEqualTo(2);
        assertThat(row.ownerId()).isEqualTo(OWNER);
        assertThat(row.ownerLogin()).isEqualTo("owner");
        assertThat(row.leagueApiIds()).containsExactly(LEAGUE);

        assertThat(adminGroupService.search(code.toLowerCase(), null, 0, 50).groups())
                .extracting(AdminGroupPage.Row::id).containsExactly(groupId);
        assertThat(adminGroupService.search(null, FRIEND, 0, 50).groups())
                .extracting(AdminGroupPage.Row::id).contains(groupId);
        assertThat(adminGroupService.search(null, OUTSIDER, 0, 50).groups())
                .extracting(AdminGroupPage.Row::id).doesNotContain(groupId);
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
    void statsCountTheGroupsAndTheirCompetitions() {
        groupWithAFriend("ADM Statystyki");

        AdminGroupStats stats = adminGroupService.stats();

        assertThat(stats.groups()).isPositive();
        assertThat(stats.playersInGroups()).isGreaterThanOrEqualTo(2);
        assertThat(stats.topCompetitions()).extracting(AdminGroupStats.Competition::leagueApiId).contains(LEAGUE);
    }
}
