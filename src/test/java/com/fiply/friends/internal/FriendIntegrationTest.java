package com.fiply.friends.internal;

import com.fiply.IntegrationTest;
import com.fiply.friends.FriendsApi;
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

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/friends-seed.sql")
class FriendIntegrationTest {

    private static final UUID ALA = UUID.fromString("f1e00000-0000-0000-0000-000000000001");
    private static final UUID BARTEK = UUID.fromString("f1e00000-0000-0000-0000-000000000002");
    private static final UUID CELINA = UUID.fromString("f1e00000-0000-0000-0000-000000000003");
    private static final UUID DELETED = UUID.fromString("f1e00000-0000-0000-0000-000000000004");

    @Autowired
    FriendService friendService;

    @Autowired
    FriendsApi friendsApi;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    StringRedisTemplate redis;

    @Autowired
    PlayerBlockedListener playerBlockedListener;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from friendships where inviter_id::text like 'f1e%' or invitee_id::text like 'f1e%'");
        jdbcTemplate.update("delete from friend_links where user_id::text like 'f1e%'");
        jdbcTemplate.update("update users set login_generated = false, demo = false where id::text like 'f1e%'");
        jdbcTemplate.update("delete from users where id::text like 'f1e00000-0000-0000-0000-0000000009%'");
        redis.delete(redis.keys("friends:invites:*"));
        jdbcTemplate.update("delete from player_blocks where blocker_id::text like 'f1e%' or blocked_id::text like 'f1e%'");
    }

    @Test
    void aPlayerSendsAtMostTwentyInvitationsADayButMayStillAcceptOne() {
        for (int number = 1; number <= FriendInviteBudget.DAILY_INVITES + 1; number++) {
            jdbcTemplate.update("insert into users (id, login, email, role, status, points, created_at, updated_at) "
                            + "values (?, ?, ?, 'USER', 'ACTIVE', 0, now(), now())",
                    invitee(number), "fanout" + number, "fanout" + number + "@example.com");
        }
        signedInAs(BARTEK);
        friendService.befriend(ALA);
        signedInAs(ALA);
        for (int number = 1; number <= FriendInviteBudget.DAILY_INVITES; number++) {
            friendService.befriend(invitee(number));
        }

        assertThatThrownBy(() -> friendService.befriend(invitee(FriendInviteBudget.DAILY_INVITES + 1)))
                .isInstanceOfSatisfying(FriendInviteLimitException.class, e ->
                        assertThat(e.retryAfter()).isPositive());
        assertThat(friendService.befriend(BARTEK).state())
                .as("accepting an invitation sends none, so the limit does not stand in its way")
                .isEqualTo(FriendshipState.FRIENDS);
    }

    private static UUID invitee(int number) {
        return UUID.fromString("f1e00000-0000-0000-0000-0000000009%02d".formatted(number));
    }

    @Test
    void aPlayerWithoutAChosenNicknameCannotHandOutALinkNorBeFoundThroughOne() {
        signedInAs(ALA);
        String code = friendService.myLink().code();
        jdbcTemplate.update("update users set login_generated = true where id = ?", ALA);

        assertThatThrownBy(() -> friendService.myLink()).isInstanceOf(NicknameRequiredException.class);
        signedInAs(CELINA);
        assertThatThrownBy(() -> friendService.befriendByLink(code))
                .as("opening the link would show the generated nickname in the friends list")
                .isInstanceOf(FriendLinkNotFoundException.class);
    }

    @Test
    void aNicknameInvitesRegardlessOfCaseAndSpaces() {
        signedInAs(ALA);

        FriendshipView view = friendService.inviteByLogin("  FR_Bartek ");

        assertThat(view.userId()).isEqualTo(BARTEK);
        assertThat(view.state()).isEqualTo(FriendshipState.INVITED_BY_ME);
        assertThatThrownBy(() -> friendService.inviteByLogin("fr_bartek"))
                .as("the second attempt says the invitation already waits")
                .isInstanceOf(AlreadyInvitedException.class);
    }

    @Test
    void invitingByNicknameSomebodyWhoAlreadyInvitedMeMakesUsFriends() {
        signedInAs(BARTEK);
        friendService.befriend(ALA);
        signedInAs(ALA);

        assertThat(friendService.inviteByLogin("fr_bartek").state()).isEqualTo(FriendshipState.FRIENDS);
        assertThatThrownBy(() -> friendService.inviteByLogin("fr_bartek"))
                .isInstanceOf(AlreadyFriendsException.class);
    }

    @Test
    void anUnknownNicknameMyOwnAGeneratedOneAndAGoneAccountAreTold() {
        signedInAs(ALA);

        assertThatThrownBy(() -> friendService.inviteByLogin("fr_nobody")).isInstanceOf(UnknownLoginException.class);
        assertThatThrownBy(() -> friendService.inviteByLogin("deleted_f1e4"))
                .isInstanceOf(UnknownLoginException.class);
        assertThatThrownBy(() -> friendService.inviteByLogin("FR_ALA"))
                .isInstanceOf(InvalidFriendRequestException.class);
        jdbcTemplate.update("update users set login_generated = true where id = ?", CELINA);
        assertThatThrownBy(() -> friendService.inviteByLogin("fr_celina"))
                .as("a generated nickname is not one anybody chose to be found by")
                .isInstanceOf(UnknownLoginException.class);
    }

    @Test
    void aDemoAccountCannotBeFoundByItsNickname() {
        jdbcTemplate.update("update users set demo = true where id = ?", CELINA);
        signedInAs(ALA);

        assertThatThrownBy(() -> friendService.inviteByLogin("fr_celina"))
                .isInstanceOf(UnknownLoginException.class);
    }

    @Test
    void invitingByNicknameNeedsANicknameOfMyOwn() {
        jdbcTemplate.update("update users set login_generated = true where id = ?", ALA);
        signedInAs(ALA);

        assertThatThrownBy(() -> friendService.inviteByLogin("fr_bartek"))
                .isInstanceOf(NicknameRequiredException.class);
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

    @Test
    void anInvitationWaitsUntilTheOtherPlayerAcceptsIt() {
        signedInAs(ALA);
        FriendshipView sent = friendService.befriend(BARTEK);

        assertThat(sent.state()).isEqualTo(FriendshipState.INVITED_BY_ME);
        assertThat(sent.login()).isEqualTo("fr_bartek");
        assertThat(friendsApi.friendsOf(ALA)).as("an invitation is not a friendship yet").isEmpty();

        signedInAs(BARTEK);
        assertThat(friendService.relation(ALA).state()).isEqualTo(FriendshipState.INVITED_ME);
        assertThat(friendService.invitations().received())
                .extracting(FriendshipView::userId)
                .containsExactly(ALA);

        FriendshipView accepted = friendService.befriend(ALA);

        assertThat(accepted.state()).isEqualTo(FriendshipState.FRIENDS);
        assertThat(friendsApi.friendsOf(ALA)).containsExactly(BARTEK);
        assertThat(friendsApi.friendsOf(BARTEK)).containsExactly(ALA);
        assertThat(friendService.invitations().received()).isEmpty();
    }

    @Test
    void invitingTwiceChangesNothing() {
        signedInAs(ALA);
        friendService.befriend(BARTEK);
        friendService.befriend(BARTEK);

        assertThat(jdbcTemplate.queryForObject("select count(*) from friendships where inviter_id = ?",
                Integer.class, ALA)).isEqualTo(1);
        assertThat(friendService.relation(BARTEK).state()).isEqualTo(FriendshipState.INVITED_BY_ME);
    }

    @Test
    void theSameDeleteWithdrawsDeclinesAndRemoves() {
        signedInAs(ALA);
        friendService.befriend(BARTEK);
        friendService.unfriend(BARTEK);
        assertThat(friendService.relation(BARTEK).state()).as("withdrawn").isEqualTo(FriendshipState.NONE);

        friendService.befriend(BARTEK);
        signedInAs(BARTEK);
        friendService.unfriend(ALA);
        assertThat(friendService.relation(ALA).state()).as("declined").isEqualTo(FriendshipState.NONE);

        signedInAs(ALA);
        friendService.befriend(BARTEK);
        signedInAs(BARTEK);
        friendService.befriend(ALA);
        friendService.unfriend(ALA);
        assertThat(friendsApi.friendsOf(ALA)).as("removed").isEmpty();
    }

    @Test
    void droppingAnInvitationNeverTakesAFriendshipWithIt() {
        signedInAs(ALA);
        friendService.befriend(BARTEK);
        signedInAs(BARTEK);
        friendService.befriend(ALA);

        signedInAs(ALA);
        assertThatThrownBy(() -> friendService.dropInvitation(BARTEK))
                .as("the invitation was accepted before the stale card was tapped")
                .isInstanceOf(AlreadyFriendsException.class);
        assertThat(friendsApi.friendsOf(ALA)).containsExactly(BARTEK);
    }

    @Test
    void droppingAnInvitationWithdrawsOrDeclinesItAndIsSafeToRepeat() {
        signedInAs(ALA);
        friendService.befriend(BARTEK);
        friendService.dropInvitation(BARTEK);
        assertThat(friendService.relation(BARTEK).state()).as("withdrawn").isEqualTo(FriendshipState.NONE);
        friendService.dropInvitation(BARTEK);

        friendService.befriend(CELINA);
        signedInAs(CELINA);
        friendService.dropInvitation(ALA);
        assertThat(friendService.relation(ALA).state()).as("declined").isEqualTo(FriendshipState.NONE);
    }

    @Test
    void aLinkCanBeReadWithoutMakingFriends() {
        signedInAs(ALA);
        String code = friendService.myLink().code();

        signedInAs(CELINA);
        FriendshipView owner = friendService.linkOwner(code.toLowerCase(java.util.Locale.ROOT));

        assertThat(owner.userId()).isEqualTo(ALA);
        assertThat(owner.login()).isEqualTo("fr_ala");
        assertThat(owner.state()).isEqualTo(FriendshipState.NONE);
        assertThat(friendsApi.friendsOf(ALA)).as("reading the link changes nothing").isEmpty();

        friendService.befriend(ALA);
        assertThat(friendService.linkOwner(code).state()).isEqualTo(FriendshipState.INVITED_BY_ME);
        assertThatThrownBy(() -> friendService.linkOwner("ZZZZZZZZ")).isInstanceOf(FriendLinkNotFoundException.class);

        signedInAs(ALA);
        assertThatThrownBy(() -> friendService.linkOwner(code)).isInstanceOf(InvalidFriendRequestException.class);
        friendService.rotateLink();
        signedInAs(CELINA);
        assertThatThrownBy(() -> friendService.linkOwner(code)).isInstanceOf(FriendLinkNotFoundException.class);
    }

    @Test
    void aPersonalLinkMakesFriendsAtOnce() {
        signedInAs(ALA);
        String code = friendService.myLink().code();
        assertThat(friendService.myLink().code()).as("the link stays put until rotated").isEqualTo(code);

        signedInAs(CELINA);
        FriendshipView view = friendService.befriendByLink(code.toLowerCase(java.util.Locale.ROOT));

        assertThat(view.userId()).isEqualTo(ALA);
        assertThat(view.state()).isEqualTo(FriendshipState.FRIENDS);
        assertThat(friendsApi.friendsOf(ALA)).containsExactly(CELINA);
    }

    @Test
    void aRotatedLinkStopsWorkingButKeepsTheFriendsItMade() {
        signedInAs(ALA);
        String old = friendService.myLink().code();
        signedInAs(CELINA);
        friendService.befriendByLink(old);

        signedInAs(ALA);
        String fresh = friendService.rotateLink().code();

        assertThat(fresh).isNotEqualTo(old);
        signedInAs(BARTEK);
        assertThatThrownBy(() -> friendService.befriendByLink(old)).isInstanceOf(FriendLinkNotFoundException.class);
        assertThat(friendsApi.friendsOf(ALA)).containsExactly(CELINA);
    }

    @Test
    void nobodyBefriendsThemselvesOrAnAccountThatIsGone() {
        signedInAs(ALA);

        assertThatThrownBy(() -> friendService.befriend(ALA)).isInstanceOf(InvalidFriendRequestException.class);
        assertThatThrownBy(() -> friendService.befriendByLink(friendService.myLink().code()))
                .isInstanceOf(InvalidFriendRequestException.class);
        assertThatThrownBy(() -> friendService.befriend(DELETED)).isInstanceOf(UnknownPlayerException.class);
        assertThatThrownBy(() -> friendService.befriend(UUID.randomUUID())).isInstanceOf(UnknownPlayerException.class);
    }

    @Test
    void aDeletedAccountTakesItsFriendshipsAndLinkWithIt() {
        signedInAs(ALA);
        friendService.befriend(BARTEK);
        friendService.myLink();
        signedInAs(BARTEK);
        friendService.befriend(ALA);
        signedInAs(CELINA);
        friendService.befriend(ALA);

        friendService.forget(ALA);

        assertThat(friendsApi.friendsOf(BARTEK)).isEmpty();
        assertThat(friendService.invitations().sent()).isEmpty();
        assertThat(jdbcTemplate.queryForObject("select count(*) from friend_links where user_id = ?",
                Integer.class, ALA)).isZero();
    }

    @Test
    void aBlockStopsFriendInvitationsBothWaysAndHidesTheBlockerFromTheBlocked() {
        signedInAs(ALA);
        String alasCode = friendService.myLink().code();
        signedInAs(BARTEK);
        String barteksCode = friendService.myLink().code();
        block(ALA, BARTEK);

        signedInAs(ALA);
        assertThatThrownBy(() -> friendService.befriend(BARTEK)).isInstanceOf(PlayerBlockedException.class);
        assertThatThrownBy(() -> friendService.inviteByLogin("fr_bartek")).isInstanceOf(PlayerBlockedException.class);
        assertThatThrownBy(() -> friendService.linkOwner(barteksCode)).isInstanceOf(PlayerBlockedException.class);
        assertThatThrownBy(() -> friendService.befriendByLink(barteksCode))
                .isInstanceOf(PlayerBlockedException.class);
        assertThat(friendService.relation(BARTEK).state()).isEqualTo(FriendshipState.NONE);

        signedInAs(BARTEK);
        assertThatThrownBy(() -> friendService.befriend(ALA))
                .as("the blocked player hears what an unknown id would")
                .isInstanceOf(UnknownPlayerException.class);
        assertThatThrownBy(() -> friendService.inviteByLogin("fr_ala")).isInstanceOf(UnknownLoginException.class);
        assertThatThrownBy(() -> friendService.linkOwner(alasCode)).isInstanceOf(FriendLinkNotFoundException.class);
        assertThatThrownBy(() -> friendService.befriendByLink(alasCode))
                .isInstanceOf(FriendLinkNotFoundException.class);

        signedInAs(CELINA);
        assertThat(friendService.befriend(ALA).state()).isEqualTo(FriendshipState.INVITED_BY_ME);

        jdbcTemplate.update("delete from player_blocks where blocker_id = ?", ALA);
        signedInAs(BARTEK);
        assertThat(friendService.befriend(ALA).state()).isEqualTo(FriendshipState.INVITED_BY_ME);
    }

    @Test
    void blockingEndsTheFriendshipAndTheWaitingInvitationsOfThePairOnly() {
        signedInAs(ALA);
        friendService.befriend(BARTEK);
        signedInAs(BARTEK);
        friendService.befriend(ALA);
        signedInAs(CELINA);
        friendService.befriend(ALA);

        PlayerBlockedEvent event = new PlayerBlockedEvent(ALA, BARTEK, OffsetDateTime.now());
        playerBlockedListener.onPlayerBlocked(event);
        playerBlockedListener.onPlayerBlocked(event);

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(friendsApi.friendsOf(ALA)).isEmpty();
            assertThat(friendsApi.friendsOf(BARTEK)).isEmpty();
        });
        signedInAs(ALA);
        assertThat(friendService.invitations().received()).extracting(FriendshipView::userId).containsExactly(CELINA);

        playerBlockedListener.onPlayerBlocked(new PlayerBlockedEvent(ALA, CELINA, OffsetDateTime.now()));

        Awaitility.await().atMost(Duration.ofSeconds(10)).until(() -> jdbcTemplate.queryForObject(
                "select count(*) from friendships where invitee_id = ?", Integer.class, ALA) == 0);
    }

    private void block(UUID blockerId, UUID blockedId) {
        jdbcTemplate.update("insert into player_blocks (id, blocker_id, blocked_id, blocked_at) "
                + "values (gen_random_uuid(), ?, ?, now())", blockerId, blockedId);
    }
}
