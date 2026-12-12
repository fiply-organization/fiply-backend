package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.SuspendedAccounts;
import com.fiply.users.internal.identity.token.TokenService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Sql("/db/admin-accounts-seed.sql")
class AdminAccountIntegrationTest {

    private static final UUID BOSS = UUID.fromString("b2e00000-0000-0000-0000-000000000001");
    private static final UUID TARGET = UUID.fromString("b2e00000-0000-0000-0000-000000000002");
    private static final UUID PEER = UUID.fromString("b2e00000-0000-0000-0000-000000000003");
    private static final UUID GONE = UUID.fromString("b2e00000-0000-0000-0000-000000000004");
    private static final UUID BANNED = UUID.fromString("b2e00000-0000-0000-0000-000000000005");

    @Autowired
    AdminAccountService adminAccountService;

    @Autowired
    TokenService tokenService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    WebApplicationContext context;

    @Autowired
    @Qualifier("suspendedAccountFilter")
    Filter suspendedAccountFilter;

    @Autowired
    SuspendedAccounts suspendedAccounts;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        signedInAs(BOSS);
        if (userRepository.findById(TARGET).map(user -> user.getStatus() == UserStatus.SUSPENDED).orElse(false)) {
            adminAccountService.reinstate(TARGET);
        }
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("delete from refresh_tokens where user_id = ?", TARGET);
        jdbcTemplate.update("update users set login = 'adm_target', login_changed_at = null where id = ?", TARGET);
        jdbcTemplate.update("delete from users where id = ?", BANNED);
        suspendedAccounts.clear(BANNED);
    }

    private void signedInAs(UUID userId) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
    }

    @Test
    void aSuspendedAccountLosesEverySessionAndCannotSignInUntilReinstated() throws Exception {
        AuthTokens tokens = tokenService.issueFor(userRepository.findById(TARGET).orElseThrow());
        signedInAs(BOSS);

        adminAccountService.suspend(TARGET, "  spam in group names ", null);

        assertThat(userRepository.findById(TARGET).orElseThrow().getSuspensionReason()).isEqualTo("spam in group names");
        assertThatThrownBy(() -> tokenService.issueFor(userRepository.findById(TARGET).orElseThrow()))
                .isInstanceOf(AccountSuspendedException.class);
        assertThatThrownBy(() -> tokenService.refresh(tokens.refreshToken()))
                .as("the suspension revoked the token, but the answer still says why rather than reporting reuse")
                .isInstanceOf(AccountSuspendedException.class);
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .addFilters(suspendedAccountFilter)
                .build();
        mockMvc.perform(get("/api/me/account")
                        .with(jwt().jwt(token -> token.subject(TARGET.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.reason").value("ACCOUNT_SUSPENDED"));

        signedInAs(BOSS);
        adminAccountService.reinstate(TARGET);

        assertThat(userRepository.findById(TARGET).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThatCode(() -> tokenService.issueFor(userRepository.findById(TARGET).orElseThrow()))
                .doesNotThrowAnyException();
        mockMvc.perform(get("/api/me/account")
                        .with(jwt().jwt(token -> token.subject(TARGET.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isOk());
    }

    @Test
    void anAdminRenamesAPlayerWithoutStartingTheirWaitAndNeverOntoATakenName() {
        signedInAs(BOSS);

        adminAccountService.rename(TARGET, "Clean Name");

        User renamed = userRepository.findById(TARGET).orElseThrow();
        assertThat(renamed.getLogin()).isEqualTo("Clean Name");
        assertThat(renamed.getLoginChangedAt())
                .as("the player did not choose this name, so they may pick another one at once")
                .isNull();
        assertThatThrownBy(() -> adminAccountService.rename(TARGET, "ADM_BOSS"))
                .isInstanceOf(IdentityConflictException.class);
        assertThatThrownBy(() -> adminAccountService.rename(PEER, "Another Name"))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.ADMIN_ACCOUNT));
    }

    @Test
    void anAdminDeletesAnAccountTheWayItsOwnerWould() {
        signedInAs(BOSS);

        adminAccountService.delete(GONE);

        assertThat(userRepository.findById(GONE).orElseThrow().isDeleted()).isTrue();
        assertThatThrownBy(() -> adminAccountService.delete(GONE))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.ACCOUNT_DELETED));
    }

    @Test
    void deletingASuspendedAccountKeepsItsOldTokenOut() throws Exception {
        jdbcTemplate.update("""
                insert into users (id, login, email, role, status, points, created_at, updated_at)
                values (?, 'adm_banned', 'adm_banned@example.com', 'USER', 'ACTIVE', 0, now(), now())
                """, BANNED);
        signedInAs(BOSS);
        adminAccountService.suspend(BANNED, "cheating", null);
        adminAccountService.delete(BANNED);

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .addFilters(suspendedAccountFilter)
                .build();
        mockMvc.perform(get("/api/me/account")
                        .with(jwt().jwt(token -> token.subject(BANNED.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_USER"))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.reason").value("ACCOUNT_DELETED"));
    }

    @Test
    void anAdminCannotActOnTheirOwnOrAnotherAdminsAccount() {
        signedInAs(BOSS);

        assertThatThrownBy(() -> adminAccountService.suspend(BOSS, null, null))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.OWN_ACCOUNT));
        assertThatThrownBy(() -> adminAccountService.delete(PEER))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.ADMIN_ACCOUNT));
        assertThatThrownBy(() -> adminAccountService.suspend(UUID.randomUUID(), null, null))
                .isInstanceOf(PlayerNotFoundException.class);
    }
}
