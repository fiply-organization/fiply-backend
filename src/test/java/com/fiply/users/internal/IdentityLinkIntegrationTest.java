package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/identity-link-seed.sql")
class IdentityLinkIntegrationTest {

    private static final UUID MAIN = UUID.fromString("98e00000-0000-0000-0000-000000000001");
    private static final UUID RELAY = UUID.fromString("98e00000-0000-0000-0000-000000000002");
    private static final UUID BUSY = UUID.fromString("98e00000-0000-0000-0000-000000000003");
    private static final UUID FRESH = UUID.fromString("98e00000-0000-0000-0000-000000000004");

    private static final VerifiedIdentity UNUSED_GOOGLE =
            new VerifiedIdentity(Provider.GOOGLE, "google-new", "main@gmail.com", true);
    private static final VerifiedIdentity RELAY_APPLE =
            new VerifiedIdentity(Provider.APPLE, "apple-relay", "relay@privaterelay.appleid.com", true);
    private static final VerifiedIdentity BUSY_GOOGLE =
            new VerifiedIdentity(Provider.GOOGLE, "google-busy", "busy@example.com", true);

    @Autowired
    IdentityLinkService identityLinkService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void signOutOnceTheCleanupHasSettled() {
        for (UUID player : List.of(MAIN, RELAY, BUSY, FRESH)) {
            if ("DELETED".equals(status(player))) {
                Awaitility.await().atMost(Duration.ofSeconds(10)).until(
                        () -> count("select count(*) from group_members where user_id = ?", player) == 0);
            }
        }
        SecurityContextHolder.clearContext();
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

    private String status(UUID userId) {
        return jdbcTemplate.queryForObject("select status from users where id = ?", String.class, userId);
    }

    private UUID ownerOf(Provider provider, String subject) {
        return jdbcTemplate.queryForObject("select user_id from user_identities where provider = ? and subject = ?",
                UUID.class, provider.name(), subject);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    @Test
    void aSuspendedAccountCannotBeMergedAwayFromANewOne() {
        jdbcTemplate.update("update users set status = 'SUSPENDED', suspended_at = now() where id = ?", BUSY);
        signedInAs(FRESH);

        assertThatThrownBy(() -> identityLinkService.link(BUSY_GOOGLE, AccountToKeep.CURRENT))
                .as("taking the suspended account's sign-in onto a fresh account would leave the suspension "
                        + "on a deleted husk that no admin can act on")
                .isInstanceOf(AccountSuspendedException.class);
        assertThat(status(BUSY)).isEqualTo("SUSPENDED");
        assertThat(ownerOf(Provider.GOOGLE, "google-busy")).isEqualTo(BUSY);
    }

    @Test
    void aDeletedAccountCannotPickUpANewSignIn() {
        jdbcTemplate.update("update users set status = 'DELETED' where id = ?", FRESH);
        signedInAs(FRESH);

        assertThatThrownBy(() -> identityLinkService.link(UNUSED_GOOGLE, null))
                .as("a token that outlived the deletion must not give the account a lasting way back in")
                .isInstanceOf(InvalidCredentialsException.class);
        assertThat(count("select count(*) from user_identities where subject = 'google-new'")).isZero();
    }

    @Test
    void aSignInNobodyUsesIsAddedToTheAccount() {
        signedInAs(MAIN);

        IdentityLinkResult result = identityLinkService.link(UNUSED_GOOGLE, null);

        assertThat(result.switchedTo()).isNull();
        assertThat(result.account().loginMethods()).containsExactly("EMAIL", "GOOGLE");
        assertThat(ownerOf(Provider.GOOGLE, "google-new")).isEqualTo(MAIN);
    }

    @Test
    void theEmptyAccountAHiddenAppleAddressMadeIsFoldedIntoTheSignedInOne() {
        signedInAs(MAIN);

        IdentityLinkResult result = identityLinkService.link(RELAY_APPLE, null);

        assertThat(result.switchedTo()).as("the player stays where they are").isNull();
        assertThat(result.account().id()).isEqualTo(MAIN);
        assertThat(result.account().loginMethods()).containsExactly("APPLE", "EMAIL");
        assertThat(ownerOf(Provider.APPLE, "apple-relay")).isEqualTo(MAIN);
        assertThat(status(RELAY)).isEqualTo("DELETED");
        assertThat(status(MAIN)).isEqualTo("ACTIVE");
    }

    @Test
    void signedIntoTheEmptyAccountThePlayerIsMovedToTheOneInUse() {
        signedInAs(FRESH);

        IdentityLinkResult result = identityLinkService.link(BUSY_GOOGLE, null);

        assertThat(result.account().id()).isEqualTo(BUSY);
        assertThat(result.switchedTo()).as("the old session belonged to the deleted account").isNotNull();
        assertThat(status(FRESH)).isEqualTo("DELETED");
        assertThat(count("select count(*) from user_identities where user_id = ?", FRESH))
                .as("an email sign-in is the address of its own account, so it goes with it")
                .isZero();
        assertThat(count("select count(*) from refresh_tokens where user_id = ? and revoked_at is null", BUSY))
                .isEqualTo(1);
    }

    @Test
    void twoAccountsInUseAreLeftAloneUntilThePlayerChooses() {
        signedInAs(MAIN);

        assertThatThrownBy(() -> identityLinkService.link(BUSY_GOOGLE, null))
                .isInstanceOfSatisfying(IdentityLinkRefusedException.class, e -> assertThat(e.reason())
                        .isEqualTo(IdentityLinkRefusedException.Reason.BOTH_ACCOUNTS_IN_USE));
        assertThat(status(BUSY)).isEqualTo("ACTIVE");
        assertThat(ownerOf(Provider.GOOGLE, "google-busy")).isEqualTo(BUSY);
    }

    @Test
    void thePlayersChoiceDecidesWhichAccountInUseStays() {
        signedInAs(MAIN);

        IdentityLinkResult result = identityLinkService.link(BUSY_GOOGLE, AccountToKeep.CURRENT);

        assertThat(result.switchedTo()).isNull();
        assertThat(ownerOf(Provider.GOOGLE, "google-busy")).isEqualTo(MAIN);
        assertThat(status(BUSY)).isEqualTo("DELETED");
        assertThat(jdbcTemplate.queryForObject("select points from users where id = ?", Integer.class, MAIN))
                .as("the account that stays keeps its own points, nothing is added up")
                .isEqualTo(9);
    }

    @Test
    void linkingASignInTheAccountAlreadyHasChangesNothing() {
        signedInAs(BUSY);

        IdentityLinkResult result = identityLinkService.link(BUSY_GOOGLE, AccountToKeep.OTHER);

        assertThat(result.switchedTo()).isNull();
        assertThat(result.account().id()).isEqualTo(BUSY);
        assertThat(status(BUSY)).isEqualTo("ACTIVE");
    }
}
