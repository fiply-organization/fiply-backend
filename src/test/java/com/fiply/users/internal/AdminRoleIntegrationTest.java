package com.fiply.users.internal;

import com.fiply.IntegrationTest;
import com.fiply.config.mail.BrandedMail;
import com.fiply.config.mail.MailQueue;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserRepository;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.util.List;
import java.net.URI;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Sql("/db/admin-roles-seed.sql")
@TestPropertySource(properties = {"app.auth.review.email=role_review@example.com", "app.auth.review.code=246810"})
class AdminRoleIntegrationTest {

    private static final UUID BOSS_A = UUID.fromString("b3e00000-0000-0000-0000-000000000001");
    private static final UUID BOSS_B = UUID.fromString("b3e00000-0000-0000-0000-000000000002");
    private static final UUID PLAYER = UUID.fromString("b3e00000-0000-0000-0000-000000000003");
    private static final UUID BANNED = UUID.fromString("b3e00000-0000-0000-0000-000000000004");
    private static final UUID REVIEWER = UUID.fromString("b3e00000-0000-0000-0000-000000000005");

    @Autowired
    AdminRoleService adminRoleService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    WebApplicationContext context;

    @Autowired
    @Qualifier("adminRoleFilter")
    Filter adminRoleFilter;

    @MockitoBean
    MailQueue mailQueue;

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        jdbcTemplate.update("update users set role = 'USER' where id in (?, ?)", PLAYER, REVIEWER);
        jdbcTemplate.update("update users set role = 'ADMIN' where id in (?, ?)", BOSS_A, BOSS_B);
        jdbcTemplate.update("delete from email_login_codes where user_id in (?, ?)", BOSS_A, BOSS_B);
    }

    private void signedInAs(UUID userId) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject(userId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
    }

    private String codeSentTo(String email) {
        ArgumentCaptor<BrandedMail> sent = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue, atLeastOnce()).enqueueCode(sent.capture());
        List<BrandedMail> codes = sent.getAllValues().stream()
                .filter(mail -> mail.to().equals(email) && mail.code() != null)
                .toList();
        clearInvocations(mailQueue);
        return codes.getLast().code();
    }

    private List<BrandedMail> noticesTo(String email) {
        ArgumentCaptor<BrandedMail> sent = ArgumentCaptor.forClass(BrandedMail.class);
        verify(mailQueue, atLeastOnce()).enqueue(sent.capture());
        return sent.getAllValues().stream().filter(mail -> mail.to().equals(email) && mail.code() == null).toList();
    }

    private UserGlobalRole roleOf(UUID userId) {
        return userRepository.findById(userId).orElseThrow().getRole();
    }

    @Test
    void anAdminGrantsAndTakesAwayTheRoleWithACodeFromTheirOwnMailbox() {
        signedInAs(BOSS_A);

        adminRoleService.sendCode();
        adminRoleService.change(PLAYER, UserGlobalRole.ADMIN, codeSentTo("role_boss_a@example.com"));

        assertThat(roleOf(PLAYER)).isEqualTo(UserGlobalRole.ADMIN);
        assertThat(noticesTo("role_player@example.com")).singleElement()
                .satisfies(mail -> assertThat(mail.subject()).isEqualTo("You are now a Fiply admin"));

        adminRoleService.sendCode();
        adminRoleService.change(PLAYER, UserGlobalRole.USER, codeSentTo("role_boss_a@example.com"));

        assertThat(roleOf(PLAYER)).isEqualTo(UserGlobalRole.USER);
        assertThat(noticesTo("role_player@example.com")).singleElement()
                .satisfies(mail -> assertThat(mail.subject()).isEqualTo("Your Fiply admin role was removed"));
    }

    @Test
    void aWrongOrSpentCodeChangesNothing() {
        signedInAs(BOSS_B);
        adminRoleService.sendCode();
        String code = codeSentTo("role_boss_b@example.com");
        String wrong = code.equals("000000") ? "111111" : "000000";

        assertThatThrownBy(() -> adminRoleService.change(PLAYER, UserGlobalRole.ADMIN, wrong))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.INVALID_CODE));
        assertThat(roleOf(PLAYER)).isEqualTo(UserGlobalRole.USER);

        adminRoleService.change(PLAYER, UserGlobalRole.ADMIN, code);
        assertThatThrownBy(() -> adminRoleService.change(PLAYER, UserGlobalRole.USER, code))
                .as("a code works once")
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.INVALID_CODE));
        assertThat(roleOf(PLAYER)).isEqualTo(UserGlobalRole.ADMIN);
    }

    @Test
    void anAdminCannotChangeTheirOwnRoleNorPromoteASuspendedAccount() {
        signedInAs(BOSS_A);

        assertThatThrownBy(() -> adminRoleService.change(BOSS_A, UserGlobalRole.USER, "123456"))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.OWN_ACCOUNT));
        assertThatThrownBy(() -> adminRoleService.change(BANNED, UserGlobalRole.ADMIN, "123456"))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.ACCOUNT_SUSPENDED));
        assertThatThrownBy(() -> adminRoleService.change(UUID.randomUUID(), UserGlobalRole.ADMIN, "123456"))
                .isInstanceOf(PlayerNotFoundException.class);
    }

    @Test
    void theStoreReviewAccountNeverBecomesAnAdmin() throws Exception {
        signedInAs(BOSS_A);
        adminRoleService.sendCode();

        assertThatThrownBy(() -> adminRoleService.change(REVIEWER, UserGlobalRole.ADMIN,
                codeSentTo("role_boss_a@example.com")))
                .isInstanceOfSatisfying(AdminActionRefusedException.class, e ->
                        assertThat(e.reason()).isEqualTo(AdminActionRefusedException.Reason.REVIEW_ACCOUNT));
        assertThat(roleOf(REVIEWER)).isEqualTo(UserGlobalRole.USER);

        jdbcTemplate.update("update users set role = 'ADMIN' where id = ?", REVIEWER);
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .addFilters(adminRoleFilter)
                .build();
        mockMvc.perform(get("/api/admin/jobs")
                        .with(jwt().jwt(token -> token.subject(REVIEWER.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void aTokenStillCarryingTheAdminRoleIsTurnedAwayOnceTheRoleIsGone() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .addFilters(adminRoleFilter)
                .build();

        mockMvc.perform(get("/api/admin/jobs")
                        .with(jwt().jwt(token -> token.subject(BOSS_B.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());

        jdbcTemplate.update("update users set role = 'USER' where id = ?", BOSS_B);

        mockMvc.perform(get("/api/admin/jobs")
                        .with(jwt().jwt(token -> token.subject(BOSS_B.toString()))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void aPercentEncodedAdminPathStillChecksTheRoleInTheDatabase() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .addFilters(adminRoleFilter)
                .build();
        jdbcTemplate.update("update users set role = 'USER' where id = ?", BOSS_B);
        try {
            mockMvc.perform(get(URI.create("/api/%61dmin/jobs"))
                            .with(jwt().jwt(token -> token.subject(BOSS_B.toString()))
                                    .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                    .andExpect(status().isForbidden());
        } finally {
            jdbcTemplate.update("update users set role = 'ADMIN' where id = ?", BOSS_B);
        }
    }
}
