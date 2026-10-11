package com.fiply.groups.internal;

import com.fiply.IntegrationTest;
import com.fiply.leaderboard.internal.Leaderboard;
import com.fiply.leaderboard.internal.LeaderboardQueryService;
import com.fiply.leaderboard.internal.LeaderboardScope;
import com.fiply.leaderboard.internal.SeasonNotTrackedException;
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
class GroupSeasonStandingIntegrationTest {

    private static final UUID OWNER = UUID.fromString("92e00000-0000-0000-0000-000000000001");
    private static final UUID FRIEND = UUID.fromString("92e00000-0000-0000-0000-000000000002");
    private static final long UPCOMING = 975001L;
    private static final long OTHER_UPCOMING = 975002L;
    private static final long FINISHED = 975003L;

    @Autowired
    GroupCommandService commandService;

    @Autowired
    GroupQueryService queryService;

    @Autowired
    GroupSeasons groupSeasons;

    @Autowired
    LeaderboardQueryService leaderboard;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from user_predictions where fixture_api_id between 975900 and 975999");
        jdbcTemplate.update("delete from group_season_members where group_id in (select id from groups where name like 'SEASON %')");
        jdbcTemplate.update("delete from group_leagues where group_id in (select id from groups where name like 'SEASON %')");
        jdbcTemplate.update("delete from group_members where group_id in (select id from groups where name like 'SEASON %')");
        jdbcTemplate.update("delete from groups where name like 'SEASON %'");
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

    private void settledBet(UUID userId, long fixtureApiId, long leagueApiId, int seasonYear, int points, int max) {
        jdbcTemplate.update("""
                insert into user_predictions (id, user_id, scope, fixture_api_id, fixture_league_api_id,
                                              fixture_season_year, bet_type, predicted_home_goals,
                                              predicted_away_goals, result, outcome, global_points, max_points,
                                              settled_at, created_at, updated_at, kickoff_at)
                values (?, ?, 'MATCH', ?, ?, ?, 'EXACT_SCORE', 1, 0, ?, ?, ?, ?, now(), now(), now(), now())
                """, UUID.randomUUID(), userId, fixtureApiId, leagueApiId, seasonYear,
                points > 0 ? "WON" : "LOST", points > 0 ? "EXACT_HIT" : "MISS", points, max);
    }

    private String inviteCodeOf(UUID groupId) {
        return jdbcTemplate.queryForObject("select invite_code from groups where id = ?", String.class, groupId);
    }

    @Test
    void aFinishedSeasonKeepsTheMembersItEndedWithAndLeavesTheActiveStanding() {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup("SEASON Ekipa", List.of(UPCOMING, FINISHED));
        settledBet(OWNER, 975901, UPCOMING, 2026, 4, 4);
        settledBet(OWNER, 975902, FINISHED, 2025, 2, 4);
        settledBet(FRIEND, 975903, FINISHED, 2025, 4, 4);

        signedInAs(FRIEND);
        commandService.joinByCode(inviteCodeOf(groupId));

        GroupDetail detail = queryService.detail(groupId);
        assertThat(detail.leagueApiIds()).as("a finished season is no longer one of the group's competitions")
                .containsExactly(UPCOMING);
        assertThat(detail.seasons()).extracting(GroupDetail.TrackedSeason::leagueApiId,
                        GroupDetail.TrackedSeason::seasonYear, GroupDetail.TrackedSeason::status)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(UPCOMING, 2026, GroupDetail.SeasonStatus.UPCOMING),
                        org.assertj.core.groups.Tuple.tuple(FINISHED, 2025, GroupDetail.SeasonStatus.FINISHED));

        Leaderboard active = leaderboard.standing(LeaderboardScope.GLOBAL, groupId, null, null, null, null, null);
        assertThat(active.finished()).isFalse();
        assertThat(active.rows()).extracting(Leaderboard.Row::userId, Leaderboard.Row::points)
                .as("only the active season counts, so the friend's four points from last season do not")
                .containsExactly(org.assertj.core.groups.Tuple.tuple(OWNER, 4),
                        org.assertj.core.groups.Tuple.tuple(FRIEND, 0));

        Leaderboard finalStanding = leaderboard.standing(LeaderboardScope.GLOBAL, groupId, FINISHED, 2025, null,
                null, null);
        assertThat(finalStanding.finished()).isTrue();
        assertThat(finalStanding.rows()).extracting(Leaderboard.Row::userId)
                .as("the friend joined after the season ended, so the final table is the owner's alone")
                .containsExactly(OWNER);
        assertThat(finalStanding.rows().getFirst().points()).isEqualTo(2);
        assertThat(finalStanding.rows().getFirst().accuracy()).isEqualTo(0.5);
    }

    @Test
    void theHourlyJobFreezesASeasonNobodyTouched() {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup("SEASON Samotnik", List.of(FINISHED));

        int frozen = groupSeasons.freezeEveryFinishedSeason();

        assertThat(frozen).isGreaterThanOrEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select finished_at is not null from group_leagues where group_id = ?", Boolean.class, groupId))
                .isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from group_season_members where group_id = ?", Integer.class, groupId))
                .isEqualTo(1);
    }

    @Test
    void anUpcomingSeasonCanBeDroppedAndTakenBack() {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup("SEASON Ekipa", List.of(UPCOMING, OTHER_UPCOMING));

        commandService.update(groupId, "SEASON Ekipa", List.of(OTHER_UPCOMING));
        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(OTHER_UPCOMING);

        commandService.update(groupId, "SEASON Ekipa", List.of(UPCOMING, OTHER_UPCOMING));
        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(UPCOMING, OTHER_UPCOMING);
    }

    @Test
    void aSeasonTheGroupNeverTrackedHasNoStanding() {
        signedInAs(OWNER);
        UUID groupId = commandService.createGroup("SEASON Ekipa", List.of(UPCOMING));

        assertThatThrownBy(() -> leaderboard.standing(LeaderboardScope.GLOBAL, groupId, FINISHED, 2025, null, null, null))
                .isInstanceOf(SeasonNotTrackedException.class);
    }

    @Test
    void aCompetitionWithoutACurrentSeasonCannotBeTracked() {
        signedInAs(OWNER);

        assertThatThrownBy(() -> commandService.createGroup("SEASON Ekipa", List.of(975999L)))
                .isInstanceOf(InvalidGroupException.class);
    }
}
