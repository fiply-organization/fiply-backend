package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.identity.EmailChangeTicket;
import com.fiply.users.internal.identity.Tokens;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class EmailChangeAttemptsIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("94e00000-0000-0000-0000-0000000000ff");
    private static final UUID CODE_ID = UUID.fromString("94c00000-0000-0000-0000-0000000000ff");
    private static final UUID IDENTITY_ID = UUID.fromString("94d00000-0000-0000-0000-0000000000ff");
    private static final String NEW_EMAIL = "brand-new@example.com";
    private static final UUID SESSION = UUID.fromString("94e00000-0000-0000-0000-00000000c0c0");
    private static final String CODE_HASH =
            "8d969eef6ecad3c29a3a629280e686cf0c3f5d5a86aff3ca12020c923adc6c92";

    @Autowired
    AccountUpdateService accountUpdateService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    EmailChangeTicket emailChangeTicket;

    @BeforeEach
    void givenAPendingEmailChange() {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'changer', 'changer@example.com', 'USER', 'ACTIVE', 0, now(), now())
                on conflict (id) do nothing
                """, PLAYER);
        jdbcTemplate.update("""
                insert into user_identities (id, user_id, provider, subject, email, created_at)
                values (?, ?, 'EMAIL', 'changer@example.com', 'changer@example.com', now())
                on conflict (id) do nothing
                """, IDENTITY_ID, PLAYER);
        jdbcTemplate.update("""
                insert into email_login_codes (id, email, purpose, user_id, code_hash, attempts,
                                               created_at, expires_at)
                values (?, ?, 'EMAIL_CHANGE', ?, ?, 0, now(), now() + interval '10 minutes')
                on conflict (id) do nothing
                """, CODE_ID, NEW_EMAIL, PLAYER, CODE_HASH);

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(PLAYER.toString())
                .claim(Tokens.SESSION_CLAIM, SESSION.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        emailChangeTicket.grant(PLAYER, SESSION);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        emailChangeTicket.revoke(PLAYER);
        jdbcTemplate.update("delete from email_login_codes where id = ?", CODE_ID);
        jdbcTemplate.update("delete from user_identities where id = ?", IDENTITY_ID);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    private int storedAttempts() {
        Integer attempts = jdbcTemplate.queryForObject(
                "select attempts from email_login_codes where id = ?", Integer.class, CODE_ID);
        return attempts == null ? 0 : attempts;
    }

    @Test
    void aWrongCodeIsCountedEvenThoughTheRejectionRollsTheRequestBack() {
        assertThatThrownBy(() -> accountUpdateService.confirmEmailChange(NEW_EMAIL, "000000"))
                .isInstanceOf(InvalidCredentialsException.class);

        assertThat(storedAttempts())
                .as("without this the five attempt fuse never blows and a six digit code is guessable")
                .isEqualTo(1);
    }

    @Test
    void theFuseBlowsAfterFiveWrongCodes() {
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThatThrownBy(() -> accountUpdateService.confirmEmailChange(NEW_EMAIL, "000000"))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        assertThat(storedAttempts()).isEqualTo(5);
        assertThatThrownBy(() -> accountUpdateService.confirmEmailChange(NEW_EMAIL, "123456"))
                .as("the sixth try is refused even when the code is finally right")
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
