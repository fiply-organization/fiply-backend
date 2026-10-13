package com.fiply.users.internal;

import com.fiply.users.internal.domain.Language;
import com.fiply.IntegrationTest;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.VerifiedIdentity;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@Sql("/db/sign-up-abandon-seed.sql")
class SignUpAbandonIntegrationTest {

    private static final UUID FRESH = UUID.fromString("9ae00000-0000-0000-0000-000000000001");
    private static final UUID NAMED = UUID.fromString("9ae00000-0000-0000-0000-000000000002");
    private static final UUID BETTOR = UUID.fromString("9ae00000-0000-0000-0000-000000000003");
    private static final UUID JOINER = UUID.fromString("9ae00000-0000-0000-0000-000000000004");
    private static final String FRESH_EMAIL = "fresh@abandon.example.com";

    @Autowired
    SignUpAbandonService signUpAbandonService;

    @Autowired
    AccountService accountService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @AfterEach
    void signOutOnceTheCleanupHasSettled() {
        Awaitility.await().atMost(Duration.ofSeconds(10)).until(
                () -> count("select count(*) from users where id = ?", FRESH) == 1
                        || count("select count(*) from device_tokens where user_id = ?", FRESH) == 0);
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

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    @Test
    void abandoningTheNicknameStepLeavesNothingOfTheAccountBehind() {
        signedInAs(FRESH);

        signUpAbandonService.abandon();

        assertThat(count("select count(*) from users where id = ?", FRESH)).isZero();
        assertThat(count("select count(*) from users where lower(email) = ?", FRESH_EMAIL))
                .as("the app promises that nothing is kept, and the address is what matters most")
                .isZero();
        assertThat(count("select count(*) from user_identities where user_id = ?", FRESH)).isZero();
        assertThat(count("select count(*) from refresh_tokens where user_id = ?", FRESH)).isZero();
        assertThat(count("select count(*) from email_login_codes where email = ?", FRESH_EMAIL)).isZero();
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertThat(count("select count(*) from device_tokens where user_id = ?", FRESH)).isZero();
            assertThat(count("select count(*) from notification_settings where user_id = ?", FRESH)).isZero();
        });
    }

    @Test
    void signingInAgainAfterAbandoningStartsFromScratch() {
        signedInAs(FRESH);
        signUpAbandonService.abandon();

        ResolvedAccount again = accountService.resolveOrCreate(
                new VerifiedIdentity(Provider.EMAIL, FRESH_EMAIL, FRESH_EMAIL, true), Language.EN);

        assertThat(again.created()).as("the app shows the nickname step and the slides again").isTrue();
        assertThat(again.user().getId()).isNotEqualTo(FRESH);
    }

    @Test
    void abandoningTwiceChangesNothingTheSecondTime() {
        signedInAs(FRESH);
        signUpAbandonService.abandon();

        assertThatCode(signUpAbandonService::abandon)
                .as("the access token outlives the account by up to 15 minutes, and a retry must not fail")
                .doesNotThrowAnyException();
    }

    @Test
    void aPlayerWhoChoseANicknameHasFinishedSigningUp() {
        signedInAs(NAMED);

        assertThatThrownBy(signUpAbandonService::abandon)
                .isInstanceOfSatisfying(SignUpNotAbandonableException.class, e ->
                        assertThat(e.reason()).isEqualTo(SignUpNotAbandonableException.Reason.NICKNAME_CHOSEN));
        assertThat(count("select count(*) from users where id = ?", NAMED)).isEqualTo(1);
    }

    @Test
    void anAccountWithAPredictionIsNotAnAbandonedSignUp() {
        signedInAs(BETTOR);

        assertThatThrownBy(signUpAbandonService::abandon)
                .isInstanceOfSatisfying(SignUpNotAbandonableException.class, e ->
                        assertThat(e.reason()).isEqualTo(SignUpNotAbandonableException.Reason.ACCOUNT_IN_USE));
        assertThat(count("select count(*) from users where id = ?", BETTOR))
                .as("a hard delete would leave the prediction pointing at nobody")
                .isEqualTo(1);
    }

    @Test
    void anAccountInAGroupIsNotAnAbandonedSignUp() {
        signedInAs(JOINER);

        assertThatThrownBy(signUpAbandonService::abandon)
                .isInstanceOfSatisfying(SignUpNotAbandonableException.class, e ->
                        assertThat(e.reason()).isEqualTo(SignUpNotAbandonableException.Reason.ACCOUNT_IN_USE));
        assertThat(count("select count(*) from group_members where user_id = ?", JOINER)).isEqualTo(1);
    }
}
