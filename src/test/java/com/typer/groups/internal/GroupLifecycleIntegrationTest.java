package com.typer.groups.internal;

import com.typer.IntegrationTest;
import com.typer.groups.GroupInfo;
import com.typer.groups.GroupMemberPreview;
import com.typer.groups.GroupsApi;
import com.typer.groups.RulesetPoints;
import com.typer.groups.internal.domain.MemberRole;
import com.typer.groups.internal.domain.RulesetValues;
import com.typer.shared.game.BetType;
import com.typer.shared.game.PredictionOutcome;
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
@Sql("/db/group-crud-seed.sql")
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
        jdbcTemplate.update("delete from group_leagues where group_id in (select id from groups where name like 'IT %')");
        jdbcTemplate.update("delete from group_members where group_id in (select id from groups where name like 'IT %')");
        jdbcTemplate.update("delete from groups where name like 'IT %'");
        jdbcTemplate.update("delete from point_rulesets where is_default = false");
    }

    private int customRulesetCount() {
        return jdbcTemplate.queryForObject(
                "select count(*) from point_rulesets where is_default = false", Integer.class);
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
        return commandService.createGroup("IT Ekipa", List.of(1001L, 1002L));
    }

    @Test
    void creatingAGroupMakesTheCreatorItsOwner() {
        UUID groupId = groupOwnedByOwner();

        GroupDetail detail = queryService.detail(groupId);
        assertThat(detail.name()).isEqualTo("IT Ekipa");
        assertThat(detail.iAmOwner()).isTrue();
        assertThat(detail.leagueApiIds()).containsExactly(1001L, 1002L);
        assertThat(detail.members()).singleElement()
                .satisfies(member -> {
                    assertThat(member.userId()).isEqualTo(OWNER);
                    assertThat(member.role()).isEqualTo(MemberRole.OWNER);
                    assertThat(member.login()).isEqualTo("owner");
                });
    }

    @Test
    void aGroupScoresByTheDefaultRulesUntilSomebodySaysOtherwise() {
        UUID groupId = groupOwnedByOwner();

        GroupScoringRules rules = queryService.scoringRules(groupId);

        assertThat(rules.custom()).isFalse();
        assertThat(rules.points().exactScore()).isEqualTo(4);
        assertThat(rules.points().winner()).isEqualTo(2);
        assertThat(rules.points().scorer()).isEqualTo(2);
        assertThat(rules.points().assist()).isEqualTo(2);
        assertThat(rules.points().cards()).isEqualTo(1);
    }

    @Test
    void givingAGroupItsOwnScoringAndTakingItBackLeavesNoRulesetBehind() {
        UUID groupId = groupOwnedByOwner();

        commandService.saveScoringRules(groupId, new RulesetValues(10, 4, 2, 2, 1));

        assertThat(queryService.scoringRules(groupId).custom()).isTrue();
        assertThat(queryService.scoringRules(groupId).points().exactScore()).isEqualTo(10);

        commandService.resetScoringRules(groupId);

        assertThat(queryService.scoringRules(groupId).custom()).isFalse();
        assertThat(queryService.scoringRules(groupId).points().exactScore()).isEqualTo(4);
        assertThat(customRulesetCount()).as("the abandoned ruleset goes with it").isZero();
    }

    @Test
    void savingTwiceEditsTheOneRulesetInsteadOfLeavingAnotherBehind() {
        UUID groupId = groupOwnedByOwner();

        commandService.saveScoringRules(groupId, new RulesetValues(10, 4, 2, 2, 1));
        commandService.saveScoringRules(groupId, new RulesetValues(5, 2, 1, 1, 1));

        assertThat(customRulesetCount()).isEqualTo(1);
        assertThat(queryService.scoringRules(groupId).points().exactScore()).isEqualTo(5);
    }

    @Test
    void scoringReadsTheGroupsOwnNumbersRatherThanTheDefaultOnes() {
        UUID groupId = groupOwnedByOwner();
        commandService.saveScoringRules(groupId, new RulesetValues(10, 4, 2, 2, 1));

        RulesetPoints points = groupsApi.groupsForUserAndLeague(OWNER, 1001L).stream()
                .filter(group -> group.id().equals(groupId))
                .findFirst().orElseThrow()
                .ruleset();

        assertThat(points.pointsFor(BetType.EXACT_SCORE, PredictionOutcome.EXACT_HIT)).isEqualTo(10);
        assertThat(points.pointsFor(BetType.EXACT_SCORE, PredictionOutcome.WINNER_HIT)).isEqualTo(4);
    }

    @Test
    void aMemberReadsTheScoringAndNobodyInTheGroupDecidesIt() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);

        assertThat(queryService.scoringRules(groupId).custom()).isFalse();
        assertThatCode(() -> commandService.saveScoringRules(groupId, new RulesetValues(9, 9, 9, 9, 9)))
                .as("who may rewrite the scoring is the ADMIN rule in SecurityConfig, not group membership")
                .doesNotThrowAnyException();
    }

    @Test
    void scoringCanBeRewrittenForAGroupTheCallerHasNothingToDoWith() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(OUTSIDER);

        commandService.saveScoringRules(groupId, new RulesetValues(10, 4, 2, 2, 1));

        signedInAs(OWNER);
        assertThat(queryService.scoringRules(groupId).points().exactScore())
                .as("an administrator is not a member of the groups they administer")
                .isEqualTo(10);
    }

    @Test
    void anOutsiderAskingAboutTheScoringIsToldThereIsNoSuchGroup() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(OUTSIDER);

        assertThatThrownBy(() -> queryService.scoringRules(groupId))
                .isInstanceOf(GroupNotFoundException.class);
    }

    @Test
    void dissolvingAGroupTakesItsScoringWithIt() {
        UUID groupId = groupOwnedByOwner();
        commandService.saveScoringRules(groupId, new RulesetValues(10, 4, 2, 2, 1));

        commandService.dissolve(groupId);

        assertThat(customRulesetCount()).isZero();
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

        assertThatThrownBy(() -> commandService.rename(groupId, "IT Przejete"))
                .isInstanceOf(NotGroupOwnerException.class);
        assertThatThrownBy(() -> commandService.dissolve(groupId))
                .isInstanceOf(NotGroupOwnerException.class);
    }

    @Test
    void theOwnerCannotWalkAwayAndLeaveTheGroupHeadless() {
        UUID groupId = groupOwnedByOwner();

        assertThatThrownBy(() -> commandService.leave(groupId))
                .isInstanceOf(OwnerCannotLeaveException.class);

        assertThat(queryService.detail(groupId).members()).hasSize(1);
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
    void dissolvingRemovesTheGroupWithItsMembersAndCompetitions() {
        UUID groupId = groupOwnedByOwner();
        signedInAs(FRIEND);
        joinWithTheCode(groupId);
        signedInAs(OWNER);

        commandService.dissolve(groupId);

        assertThatThrownBy(() -> queryService.detail(groupId)).isInstanceOf(GroupNotFoundException.class);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from group_members where group_id = ?", Integer.class, groupId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from group_leagues where group_id = ?", Integer.class, groupId)).isZero();
    }

    @Test
    void replacingCompetitionsSwapsTheWholeSet() {
        UUID groupId = groupOwnedByOwner();

        commandService.replaceLeagues(groupId, List.of(1002L));

        assertThat(queryService.detail(groupId).leagueApiIds()).containsExactly(1002L);
    }

    @Test
    void renamingWithoutMentioningCompetitionsLeavesThemAlone() {
        UUID groupId = groupOwnedByOwner();
        commandService.replaceLeagues(groupId, List.of(1001L, 1002L));

        commandService.update(groupId, "Ekipa z pracy", null);

        assertThat(queryService.detail(groupId).name()).isEqualTo("Ekipa z pracy");
        assertThat(queryService.detail(groupId).leagueApiIds())
                .as("a body that never mentions competitions must not wipe them")
                .containsExactlyInAnyOrder(1001L, 1002L);
    }

    @Test
    void updatingWithAnEmptyListDeliberatelyClearsTheCompetitions() {
        UUID groupId = groupOwnedByOwner();
        commandService.replaceLeagues(groupId, List.of(1001L));

        commandService.update(groupId, "Ekipa", List.of());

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
                .as("the way out is handing over or dissolving, so no group is left headless")
                .isInstanceOf(OwnerCannotLeaveException.class);
    }

    @Test
    void removingSomebodyWhoIsNotInTheGroupIsRefused() {
        UUID groupId = groupOwnedByOwner();

        assertThatThrownBy(() -> commandService.removeMember(groupId, OUTSIDER))
                .isInstanceOf(InvalidGroupException.class);
    }
}
