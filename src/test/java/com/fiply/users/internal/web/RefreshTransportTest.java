package com.fiply.users.internal.web;

import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.AuthService;
import com.fiply.users.internal.LoginResult;
import com.fiply.users.internal.identity.AuthProperties;
import com.fiply.users.internal.identity.AuthTokens;
import jakarta.servlet.http.Cookie;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class RefreshTransportTest {

    private static final String COOKIE_NAME = "refresh_token";

    @Mock
    AuthService authService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        AuthProperties properties = new AuthProperties("iss", Duration.ofMinutes(15), Duration.ofDays(30), Duration.ofSeconds(30),
                Duration.ofMinutes(10), Duration.ofMinutes(30), "noreply@fiply.test", null,
                new AuthProperties.CodeSends(5, Duration.ofHours(1), Duration.ofSeconds(60)),
                new AuthProperties.Cookie(true, "Strict"));
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService, new RefreshCookie(properties)))
                .setControllerAdvice(new AuthExceptionHandler())
                .setValidator(validator)
                .setMessageConverters(new JacksonJsonHttpMessageConverter())
                .build();
    }

    private static LoginResult login() {
        return new LoginResult(tokens(), false);
    }

    private static AuthTokens tokens() {
        return new AuthTokens("access-jwt", "refresh-raw", 900, 2592000, "Bearer");
    }

    @Test
    void aNativeClientKeepsGettingTheRefreshTokenInTheBody() throws Exception {
        when(authService.verifyEmailCode("dev@example.com", "123456", Language.EN)).thenReturn(login());

        mockMvc.perform(post("/api/auth/email/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"dev@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value("refresh-raw"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    void aBrowserAsksForCookieTransportAndTheTokenLeavesTheBodyEntirely() throws Exception {
        when(authService.verifyEmailCode("dev@example.com", "123456", Language.EN)).thenReturn(login());

        mockMvc.perform(post("/api/auth/email/verify")
                        .header(RefreshCookie.TRANSPORT_HEADER, "cookie")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"dev@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(cookie().value(COOKIE_NAME, "refresh-raw"))
                .andExpect(cookie().httpOnly(COOKIE_NAME, true))
                .andExpect(cookie().secure(COOKIE_NAME, true))
                .andExpect(cookie().path(COOKIE_NAME, "/api/auth"));
    }

    @Test
    void theCookieIsScopedSoItNeverRidesAlongWithOrdinaryApiCalls() throws Exception {
        when(authService.verifyEmailCode("dev@example.com", "123456", Language.EN)).thenReturn(login());

        mockMvc.perform(post("/api/auth/email/verify")
                        .header(RefreshCookie.TRANSPORT_HEADER, "cookie")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"dev@example.com\",\"code\":\"123456\"}"))
                .andExpect(header().string("Set-Cookie",
                        org.hamcrest.Matchers.containsString("SameSite=Strict")));
    }

    @Test
    void refreshTakesTheTokenFromTheCookieWithoutAnyBody() throws Exception {
        when(authService.refresh("refresh-raw")).thenReturn(tokens());

        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie(COOKIE_NAME, "refresh-raw")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(cookie().value(COOKIE_NAME, "refresh-raw"));

        verify(authService).refresh(eq("refresh-raw"));
    }

    @Test
    void refreshStillAcceptsABodyForNativeClients() throws Exception {
        when(authService.refresh("from-body")).thenReturn(tokens());

        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"from-body\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").value("refresh-raw"));
    }

    @Test
    void aRefreshWithNeitherCookieNorBodyIsRejected() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loggingOutRevokesTheTokenAndWipesTheCookie() throws Exception {
        mockMvc.perform(post("/api/auth/logout").cookie(new Cookie(COOKIE_NAME, "refresh-raw")))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(COOKIE_NAME, 0));

        verify(authService).logout("refresh-raw");
    }
}
