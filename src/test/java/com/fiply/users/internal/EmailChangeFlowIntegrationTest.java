package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import com.fiply.users.internal.mail.BrandedMail;
import com.fiply.users.internal.mail.MailOutbox;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
@TestPropertySource(properties = "management.health.mail.enabled=false")
class EmailChangeFlowIntegrationTest {

    private static final UUID PLAYER = UUID.fromString("94e00000-0000-0000-0000-0000000000ee");
    private static final UUID IDENTITY_ID = UUID.fromString("94d00000-0000-0000-0000-0000000000ee");
    private static final String CURRENT_EMAIL = "before@example.com";

    @Autowired
    AccountUpdateService accountUpdateService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    MailOutbox mailSender;

    @BeforeEach
    void givenAnAccountThatSignsInByEmail() {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'mover', ?, 'USER', 'ACTIVE', 0, now(), now())
                on conflict (id) do nothing
                """, PLAYER, CURRENT_EMAIL);
        jdbcTemplate.update("""
                insert into user_identities (id, user_id, provider, subject, email, created_at)
                values (?, ?, 'EMAIL', ?, ?, now())
                on conflict (id) do nothing
                """, IDENTITY_ID, PLAYER, CURRENT_EMAIL, CURRENT_EMAIL);

        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(PLAYER.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from email_login_codes where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from user_identities where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from users where id = ?", PLAYER);
    }

    @Test
    void theCodeForTheCurrentAddressSurvivesTheCommit() {
        accountUpdateService.startCurrentEmailCheck();

        Integer stored = jdbcTemplate.queryForObject("""
                select count(*) from email_login_codes
                where user_id = ? and purpose = 'EMAIL_CHANGE_CURRENT' and email = ?
                """, Integer.class, PLAYER, CURRENT_EMAIL);
        assertThat(stored)
                .as("the column and the check constraint have to know this purpose, or the row rolls back "
                        + "after the email has already gone out")
                .isEqualTo(1);
    }

    @Test
    void theNewAddressIsRefusedUntilTheCurrentOneIsProven() {
        assertThatThrownBy(() -> accountUpdateService.startEmailChange("after@example.com"))
                .isInstanceOf(EmailChangeRefusedException.class)
                .extracting(refused -> ((EmailChangeRefusedException) refused).reason())
                .isEqualTo(EmailChangeRefusedException.Reason.CURRENT_EMAIL_NOT_CONFIRMED);
    }
}
