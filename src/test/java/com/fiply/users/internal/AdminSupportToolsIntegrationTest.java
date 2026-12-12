package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.token.TokenService;
import org.awaitility.Awaitility;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

@IntegrationTest
@Sql("/db/admin-support-seed.sql")
class AdminSupportToolsIntegrationTest {

    private static final UUID BOSS = UUID.fromString("c4e00000-0000-0000-0000-000000000001");
    private static final UUID PLAYER = UUID.fromString("c4e00000-0000-0000-0000-000000000002");

    @Autowired
    AdminAccountService adminAccountService;

    @Autowired
    AdminRoleService adminRoleService;

    @Autowired
    TokenService tokenService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    MailQueue mailQueue;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("update users set email = 'sup_player@example.com', status = 'ACTIVE', suspended_at = null, "
                + "suspension_reason = null, suspended_until = null where id = ?", PLAYER);
        jdbcTemplate.update("delete from user_identities where user_id = ?", PLAYER);
        jdbcTemplate.update("""
                insert into user_identities (id, user_id, provider, subject, email, created_at)
                values ('c4d00000-0000-0000-0000-000000000002', ?, 'EMAIL', 'sup_player@example.com',
                        'sup_player@example.com', now())
                """, PLAYER);
        jdbcTemplate.update("delete from refresh_tokens where user_id = ?", PLAYER);
        jdbcTemplate.update("delete from email_login_codes where user_id = ?", BOSS);
        jdbcTemplate.update("delete from admin_actions where admin_id = ?", BOSS);
    }

    private void signedInAsBoss() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(BOSS.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
    }

    private String codeForBoss() {
        adminRoleService.sendCode();
        ArgumentCaptor<BrandedMail> sent = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue, atLeastOnce()).enqueueCode(sent.capture());
        String code = sent.getAllValues().getLast().code();
        clearInvocations(mailQueue);
        return code;
    }

    @Test
    void signingAPlayerOutEndsEverySessionButKeepsTheAccountOpen() {
        AuthTokens tokens = tokenService.issueFor(userRepository.findById(PLAYER).orElseThrow());
        signedInAsBoss();

        adminAccountService.signOut(PLAYER);

        assertThatThrownBy(() -> tokenService.refresh(tokens.refreshToken())).isInstanceOf(RuntimeException.class);
        assertThat(userRepository.findById(PLAYER).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void aSuspensionWithAnEndIsLiftedOnceItRunsOut() {
        signedInAsBoss();

        adminAccountService.suspend(PLAYER, "flood", OffsetDateTime.now().plusDays(3));

        assertThat(userRepository.findById(PLAYER).orElseThrow().getSuspendedUntil()).isNotNull();
        assertThat(adminAccountService.reinstateEndedSuspensions())
                .as("three days are not over yet")
                .isZero();
        jdbcTemplate.update("update users set suspended_until = now() - interval '1 minute' where id = ?", PLAYER);
        assertThat(adminAccountService.reinstateEndedSuspensions()).isEqualTo(1);
        assertThat(userRepository.findById(PLAYER).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThatThrownBy(() -> adminAccountService.suspend(PLAYER, null, OffsetDateTime.now().minusHours(1)))
                .isInstanceOf(InvalidAccountUpdateException.class);
    }

    @Test
    void anAdminMovesASignInAddressOnlyWithACodeFromTheirOwnMailbox() {
        signedInAsBoss();
        assertThatThrownBy(() -> adminAccountService.changeEmail(PLAYER, "sup_new@example.com", "000000"))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.INVALID_CODE));

        adminAccountService.changeEmail(PLAYER, "sup_new@example.com", codeForBoss());

        assertThat(userRepository.findById(PLAYER).orElseThrow().getEmail()).isEqualTo("sup_new@example.com");
        assertThat(jdbcTemplate.queryForList("select subject from user_identities where user_id = ? and provider = 'EMAIL'",
                String.class, PLAYER)).containsExactly("sup_new@example.com");
        ArgumentCaptor<BrandedMail> notices = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue, atLeastOnce()).enqueue(notices.capture());
        assertThat(notices.getAllValues()).extracting(BrandedMail::to)
                .as("the old address hears about it too, so a takeover does not go unnoticed")
                .contains("sup_player@example.com", "sup_new@example.com");
        assertThatThrownBy(() -> adminAccountService.changeEmail(PLAYER, "sup_taken@example.com", codeForBoss()))
                .isInstanceOf(com.fiply.users.internal.identity.exception.IdentityConflictException.class);
    }

    @Test
    void everyAdminActionLandsInTheActionLog() {
        signedInAsBoss();

        adminAccountService.signOut(PLAYER);

        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(jdbcTemplate.queryForList(
                "select action from admin_actions where admin_id = ? and target_id = ?", String.class, BOSS,
                PLAYER.toString())).isEqualTo(List.of("SIGN_OUT")));
    }
}
