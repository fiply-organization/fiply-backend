package com.fiply.users.internal.web;

import com.fiply.users.internal.AuthService;
import com.fiply.users.internal.LoginResult;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.Provider;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AuthControllerTest {

    @Mock
    AuthService authService;

    MockMvc mockMvc;

    private static AuthProperties cookieProperties() {
        return new AuthProperties("iss", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofSeconds(30),
                Duration.ofMinutes(10), Duration.ofMinutes(30), "noreply@fiply.test", null,
                new AuthProperties.CodeSends(5, Duration.ofHours(1), Duration.ofSeconds(60)),
                new AuthProperties.Cookie(true, "Strict"));
    }

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, new RefreshCookie(cookieProperties())))
                .setControllerAdvice(new AuthExceptionHandler())
                .setValidator(validator)
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    @Test
    void social_returnsTokens() throws Exception {
        when(authService.loginWithSocial(eq(Provider.GOOGLE), eq("id-token"), eq(Language.EN)))
                .thenReturn(login());

        mockMvc.perform(post("/api/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"GOOGLE\",\"idToken\":\"id-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.newUser").value(false));
    }

    @Test
    void social_firstEverSignIn_saysSoSoTheAppCanOpenOnboarding() throws Exception {
        when(authService.loginWithSocial(eq(Provider.GOOGLE), eq("id-token"), eq(Language.EN)))
                .thenReturn(new LoginResult(tokens(), true));

        mockMvc.perform(post("/api/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"GOOGLE\",\"idToken\":\"id-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newUser").value(true));
    }

    @Test
    void refresh_neverLooksLikeAFirstSignIn() throws Exception {
        when(authService.refresh("refresh")).thenReturn(tokens());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newUser").value(false));
    }

    @Test
    void social_invalidToken_returns401() throws Exception {
        when(authService.loginWithSocial(eq(Provider.APPLE), eq("bad"), eq(Language.EN)))
                .thenThrow(new InvalidCredentialsException("Invalid APPLE identity token"));

        mockMvc.perform(post("/api/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"APPLE\",\"idToken\":\"bad\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.detail").value("Invalid APPLE identity token"));
    }

    @Test
    void social_missingIdToken_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/social")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"GOOGLE\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void startEmailCode_returns200AndDelegates() throws Exception {
        mockMvc.perform(post("/api/auth/email/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"jan@example.com\"}"))
                .andExpect(status().isOk());

        verify(authService).startEmailCode("jan@example.com", Language.EN);
    }

    @Test
    void startEmailCode_passesThePhonesLanguageForAnAddressWithNoAccountYet() throws Exception {
        mockMvc.perform(post("/api/auth/email/start")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "pl-PL,pl;q=0.9,en;q=0.8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"jan@example.com\"}"))
                .andExpect(status().isOk());

        verify(authService).startEmailCode("jan@example.com", Language.PL);
    }

    @Test
    void startEmailCode_invalidEmail_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/email/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verifyEmailCode_returnsTokens() throws Exception {
        when(authService.verifyEmailCode("jan@example.com", "123456", Language.EN)).thenReturn(login());

        mockMvc.perform(post("/api/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"jan@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access"));
    }

    @Test
    void verifyEmailCode_createsTheAccountInTheLanguageOfTheApp() throws Exception {
        when(authService.verifyEmailCode("jan@example.com", "123456", Language.PL)).thenReturn(login());

        mockMvc.perform(post("/api/auth/email/verify")
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "pl-PL,pl;q=0.9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"jan@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk());

        verify(authService).verifyEmailCode("jan@example.com", "123456", Language.PL);
    }

    @Test
    void verifyEmailCode_invalidCode_returns401() throws Exception {
        when(authService.verifyEmailCode("jan@example.com", "000000", Language.EN))
                .thenThrow(new InvalidCredentialsException("Invalid or expired code"));

        mockMvc.perform(post("/api/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"jan@example.com\",\"code\":\"000000\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void verifyEmailCode_badCodeFormat_returns400() throws Exception {
        mockMvc.perform(post("/api/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"jan@example.com\",\"code\":\"12\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void refresh_returnsTokens() throws Exception {
        when(authService.refresh("refresh")).thenReturn(tokens());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value("refresh-new"));
    }

    @Test
    void refresh_logsTheAppsTraceWithTheUserAgent(CapturedOutput output) throws Exception {
        when(authService.refresh("refresh")).thenReturn(tokens());

        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Fiply-Refresh", "k3f9.12.2")
                        .header(HttpHeaders.USER_AGENT, "okhttp/4.9.2forged line")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/auth/refresh")
                        .header("X-Fiply-Refresh", "bad value; drop")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh\"}"))
                .andExpect(status().isOk());

        assertThat(output).contains("Refresh requested: trace=k3f9.12.2 agent=okhttp/4.9.2?forged line")
                .contains("Refresh requested: trace=invalid agent=-");
    }

    @Test
    void logout_returns204AndDelegates() throws Exception {
        mockMvc.perform(post("/api/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"refresh\"}"))
                .andExpect(status().isNoContent());

        verify(authService).logout("refresh");
    }

    private LoginResult login() {
        return new LoginResult(tokens(), false);
    }

    private AuthTokens tokens() {
        return new AuthTokens("access", "refresh-new", 900, 2592000, "Bearer");
    }
}
