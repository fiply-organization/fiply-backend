package com.fiply.users.internal.web;

import com.fiply.users.internal.AccountExportService;
import com.fiply.users.internal.AccountToKeep;
import com.fiply.users.internal.AccountUpdateService;
import com.fiply.users.internal.AccountView;
import com.fiply.users.internal.ExportRequestedTooSoonException;
import com.fiply.users.internal.IdentityLinkRefusedException;
import com.fiply.users.internal.IdentityLinkResult;
import com.fiply.users.internal.IdentityLinkService;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static com.fiply.users.AvatarFixtures.BEARDED;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AccountControllerTest {

    private static final UUID PLAYER = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final String PARTS = "{\"head\":\"head-2\",\"torso\":\"torso-1\",\"eyes\":\"eyes-1\",\"nose\":\"nose-3\",\"mouth\":\"mouth-2\",\"brows\":\"brows-1\",\"beard\":\"beard-4\",\"hair\":\"hair-9\",\"skin\":\"skin-3\",\"hairColor\":\"hair-color-2\",\"eyeColor\":\"eye-color-3\"";

    @Mock
    AccountUpdateService accountUpdateService;

    @Mock
    AccountExportService accountExportService;

    @Mock
    IdentityLinkService identityLinkService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new AccountController(accountUpdateService, accountExportService, identityLinkService,
                                new RefreshCookie(cookieProperties())))
                .setControllerAdvice(new AuthExceptionHandler())
                .setValidator(validator)
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    private static AuthProperties cookieProperties() {
        return new AuthProperties("iss", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofSeconds(30),
                Duration.ofMinutes(10), Duration.ofMinutes(30), "noreply@fiply.test", null,
                new AuthProperties.CodeSends(5, Duration.ofHours(1), Duration.ofSeconds(60)),
                new AuthProperties.Cookie(true, "Strict"));
    }

    private static AccountView account(String login, String email) {
        return new AccountView(PLAYER, login, false, null, email, List.of("EMAIL"), true, null, "EN",
                OffsetDateTime.of(2026, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC));
    }

    @Test
    void account_returnsTheAccountBehindTheToken() throws Exception {
        when(accountUpdateService.currentAccount()).thenReturn(account("patryk", "patryk@example.com"));

        mockMvc.perform(get("/api/me/account"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("patryk"))
                .andExpect(jsonPath("$.email").value("patryk@example.com"))
                .andExpect(jsonPath("$.avatar").doesNotExist());
    }

    @Test
    void changeAvatar_takesThePartsAndAnswersWithTheAccount() throws Exception {
        when(accountUpdateService.changeAvatar(BEARDED)).thenReturn(new AccountView(PLAYER, "patryk", true, null,
                "patryk@example.com", List.of("EMAIL"), true, BEARDED, "EN",
                OffsetDateTime.of(2026, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC)));

        mockMvc.perform(put("/api/me/account/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARTS + ",\"shirt\":\"shirt-4\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avatar.hair").value("hair-9"))
                .andExpect(jsonPath("$.avatar.hairColor").value("hair-color-2"))
                .andExpect(jsonPath("$.avatar.shirt").value("shirt-4"));
    }

    @Test
    void changeAvatar_aMissingPart_returns400() throws Exception {
        mockMvc.perform(put("/api/me/account/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARTS + "}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(accountUpdateService);
    }

    @Test
    void changeAvatar_aPartLongerThan32Characters_returns400() throws Exception {
        mockMvc.perform(put("/api/me/account/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARTS + ",\"shirt\":\"" + "s".repeat(33) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(accountUpdateService);
    }

    @Test
    void changeAvatar_aPartThatIsNotACatalogueId_returns400() throws Exception {
        mockMvc.perform(put("/api/me/account/avatar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARTS + ",\"shirt\":\"shirt\\u000E<b>\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(accountUpdateService);
    }

    @Test
    void changeLogin_returnsTheUpdatedAccount() throws Exception {
        when(accountUpdateService.changeLogin("joki")).thenReturn(account("joki", "patryk@example.com"));

        mockMvc.perform(put("/api/me/account/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"joki\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("joki"));
    }

    @Test
    void changeLogin_takenNickname_returns409() throws Exception {
        when(accountUpdateService.changeLogin("joki"))
                .thenThrow(new IdentityConflictException("Nickname is already taken"));

        mockMvc.perform(put("/api/me/account/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"joki\"}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Nickname is already taken"));
    }

    @Test
    void changeLogin_illegalCharacters_returns400() throws Exception {
        mockMvc.perform(put("/api/me/account/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"a@b\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changeLogin_paddedWithSpaces_returns400() throws Exception {
        mockMvc.perform(put("/api/me/account/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\" Kasia\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void changeLogin_polishNameWithADiacriticOrAHyphen_isAccepted() throws Exception {
        when(accountUpdateService.changeLogin(anyString()))
                .thenAnswer(invocation -> account(invocation.getArgument(0), "patryk@example.com"));

        mockMvc.perform(put("/api/me/account/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"Paweł\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("Paweł"));
        mockMvc.perform(put("/api/me/account/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"login\":\"Anna-Maria\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("Anna-Maria"));
    }

    @Test
    void startEmailChange_returns200AndDelegates() throws Exception {
        mockMvc.perform(post("/api/me/account/email/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\"}"))
                .andExpect(status().isOk());

        verify(accountUpdateService).startEmailChange("new@example.com");
    }

    @Test
    void startEmailChange_invalidEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/me/account/email/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verifyEmailChange_returnsTheNewAddress() throws Exception {
        when(accountUpdateService.confirmEmailChange("new@example.com", "123456"))
                .thenReturn(account("patryk", "new@example.com"));

        mockMvc.perform(post("/api/me/account/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("new@example.com"));
    }

    @Test
    void deleteAccount_confirmed_returns204() throws Exception {
        mockMvc.perform(delete("/api/me/account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirm\":true}"))
                .andExpect(status().isNoContent());

        verify(accountUpdateService).deleteAccount();
    }

    @Test
    void deleteAccount_withoutConfirmation_returns400AndDeletesNothing() throws Exception {
        mockMvc.perform(delete("/api/me/account")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"confirm\":false}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountUpdateService);
    }

    @Test
    void requestExport_returns202AndSendsTheLink() throws Exception {
        mockMvc.perform(post("/api/me/account/export"))
                .andExpect(status().isAccepted());

        verify(accountExportService).requestLink();
    }

    @Test
    void requestExport_tooSoon_returns429WithRetryAfter() throws Exception {
        doThrow(new ExportRequestedTooSoonException(Duration.ofMinutes(42)))
                .when(accountExportService).requestLink();

        mockMvc.perform(post("/api/me/account/export"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "2520"));
    }

    @Test
    void verifyEmailChange_badCode_returns401() throws Exception {
        when(accountUpdateService.confirmEmailChange("new@example.com", "000000"))
                .thenThrow(new InvalidCredentialsException("Invalid or expired code"));

        mockMvc.perform(post("/api/me/account/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\",\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid or expired code"));
    }

    @Test
    void linkIdentity_keepingTheSignedInAccountSendsNoTokens() throws Exception {
        when(identityLinkService.link(Provider.APPLE, "apple-token", null))
                .thenReturn(new IdentityLinkResult(account("patryk", "patryk@example.com"), null));

        mockMvc.perform(post("/api/me/account/identities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"APPLE\",\"idToken\":\"apple-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.login").value("patryk"))
                .andExpect(jsonPath("$.tokens").doesNotExist());
    }

    @Test
    void linkIdentity_switchingToTheOtherAccountHandsOverItsTokens() throws Exception {
        when(identityLinkService.link(Provider.GOOGLE, "google-token", AccountToKeep.OTHER))
                .thenReturn(new IdentityLinkResult(account("joki", "joki@example.com"),
                        new AuthTokens("access", "refresh", 900, 2592000, "Bearer")));

        mockMvc.perform(post("/api/me/account/identities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"GOOGLE\",\"idToken\":\"google-token\",\"keep\":\"OTHER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.login").value("joki"))
                .andExpect(jsonPath("$.tokens.accessToken").value("access"))
                .andExpect(jsonPath("$.tokens.refreshToken").value("refresh"));
    }

    @Test
    void linkIdentity_twoAccountsInUseAskThePlayerToChoose() throws Exception {
        when(identityLinkService.link(Provider.APPLE, "apple-token", null))
                .thenThrow(new IdentityLinkRefusedException(IdentityLinkRefusedException.Reason.BOTH_ACCOUNTS_IN_USE,
                        "Both accounts have predictions or groups, choose which one to keep"));

        mockMvc.perform(post("/api/me/account/identities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"APPLE\",\"idToken\":\"apple-token\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("BOTH_ACCOUNTS_IN_USE"));
    }
}
