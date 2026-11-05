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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql({"/db/group-crud-seed.sql", "/db/in-play-seed.sql"})
class GroupCompetitionLockIntegrationTest {

    private static final UUID OWNER = UUID.fromString("92e00000-0000-0000-0000-000000000001");
    private static final UUID FRIEND = UUID.fromString("92e00000-0000-0000-0000-000000000002");
    private static final long RUNNING = 974001L;
    private static final long WAITING = 974002L;

    @Autowired
    GroupCommandService commandService;

    @Autowired
    GroupQueryService queryService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from group_leagues where group_id in (select id from groups where name like 'LOCK %')");
        jdbcTemplate.update("delete from group_members where group_id in (select id from groups where name like 'LOCK %')");
        jdbcTemplate.update("delete from groups where name like 'LOCK %'");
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

    private UUID groupWithAFriend(List<Long> leagues) {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup("LOCK Ekipa", leagues);
        String code = jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);
        signedInAs(FRIEND);
        commandService.joinByCode(code);
        signedInAs(OWNER);
        return groupId;
    }

    @Test
    void nobodyCanBeRemovedWhileATrackedCompetitionIsPlayed() {
        UUID groupId = groupWithAFriend(List.of(RUNNING, WAITING));

        assertThatThrownBy(() -> commandService.removeMember(groupId, FRIEND))
                .isInstanceOfSatisfying(GroupLockedException.class, e ->
                        assertThat(e.reason()).isEqualTo(GroupLockedException.Reason.MEMBER_REMOVAL_LOCKED));
        assertThat(queryService.detail(groupId).members()).hasSize(2);
    }

    @Test
    void theGroupSaysSoInAdvance() {
        UUID groupId = groupWithAFriend(List.of(RUNNING, WAITING));

        GroupDetail detail = queryService.detail(groupId);

        assertThat(detail.leaguesInPlay())
                .as("the season that has not kicked off yet is not being played")
                .containsExactly(RUNNING);
        assertThat(detail.membersRemovable()).isFalse();
    }

    @Test
    void aSeasonThatHasNotStartedLocksNothing() {
        UUID groupId = groupWithAFriend(List.of(WAITING));

        assertThat(queryService.detail(groupId).membersRemovable()).isTrue();
        assertThatCode(() -> commandService.removeMember(groupId, FRIEND)).doesNotThrowAnyException();
    }

    @Test
    void anAdminRemovesAMemberAndDropsACompetitionWhileItIsPlayed() {
        UUID groupId = groupWithAFriend(List.of(RUNNING, WAITING));

        commandService.adminRemoveMember(groupId, FRIEND);
        commandService.adminUpdate(groupId, "LOCK Ekipa", List.of(WAITING));

        GroupDetail detail = queryService.detail(groupId);
        assertThat(detail.members()).hasSize(1);
        assertThat(detail.leagueApiIds()).containsExactly(WAITING);
    }

    @Test
    void aCompetitionBeingPlayedCannotLeaveTheGroupButOneStillAheadCan() {
        UUID groupId = groupWithAFriend(List.of(RUNNING, WAITING));

        assertThatThrownBy(() -> commandService.update(groupId, "LOCK Ekipa", List.of(WAITING)))
                .isInstanceOfSatisfying(GroupLockedException.class, e ->
                        assertThat(e.reason()).isEqualTo(GroupLockedException.Reason.COMPETITION_IN_PLAY));
        assertThatCode(() -> commandService.update(groupId, "LOCK Ekipa", List.of(RUNNING)))
                .doesNotThrowAnyException();
        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(RUNNING);
    }
}
