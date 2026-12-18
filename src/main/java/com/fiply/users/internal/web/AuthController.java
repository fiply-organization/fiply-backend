package com.fiply.users.internal.web;

import com.fiply.users.internal.AuthService;
import com.fiply.users.internal.LoginResult;
import com.fiply.users.internal.domain.Language;
import com.fiply.users.internal.identity.AuthTokens;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import com.fiply.users.internal.web.dto.EmailCodeStartRequest;
import com.fiply.users.internal.web.dto.EmailCodeVerifyRequest;
import com.fiply.users.internal.web.dto.RefreshRequest;
import com.fiply.users.internal.web.dto.SocialLoginRequest;
import com.fiply.users.internal.web.dto.TokenResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.regex.Pattern;

@SecurityRequirements
@Tag(name = "Auth", description = "Passwordless authentication. The backend issues its own tokens; social "
        + "identity is verified from the provider id_token, magic links are sent by email. Send "
        + "\"X-Auth-Transport: cookie\" to get the refresh token as an HttpOnly cookie instead of in the "
        + "body: browsers should, native apps should not, since they keep it in the platform keystore.")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
class AuthController {

    static final String REFRESH_TRACE_HEADER = "X-Fiply-Refresh";
    private static final Pattern TRACE = Pattern.compile("[A-Za-z0-9._:-]{1,100}");
    private static final Pattern UNPRINTABLE = Pattern.compile("[^\\x20-\\x7E]");
    private static final int AGENT_LIMIT = 160;

    static final String MAIL_UNAVAILABLE = "The mail provider refused or timed out; the code was not sent, "
            + "so asking again is safe";
    static final String NEWCOMER_LANGUAGE = "Language a newly created account starts with (pl or en, default en), "
            + "so the emails that follow come in it too. An existing account keeps its own language; change it "
            + "with PUT /api/me/account/language";

    private final AuthService authService;
    private final RefreshCookie refreshCookie;

    @Operation(summary = "Log in with Apple or Google",
            description = "Verifies the provider id_token, provisions or links the local user, and returns access "
                    + "and refresh tokens. One account per verified address: an address that already signs in "
                    + "by code reaches that same account. An Apple private relay address is a different address, "
                    + "so it is a different account; POST /api/me/account/identities "
                    + "joins the two.")
    @Parameter(in = ParameterIn.HEADER, name = RefreshCookie.TRANSPORT_HEADER,
            description = "Set to \"cookie\" to receive the refresh token as an HttpOnly cookie")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Invalid or untrusted identity token, or the "
                    + "provider does not vouch for the address (email_verified is not true) and no account uses "
                    + "it yet: an unproven address never starts an account"),
            @ApiResponse(responseCode = "409", description = "The provider does not vouch for the address "
                    + "(email_verified is not true) and an account with that address already exists, so it is "
                    + "not linked: sign in with the method that created the account"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "502", description = "Apple or Google could not be reached to check "
                    + "the token, so nothing is known about it yet. Worth retrying; the request said nothing "
                    + "about whether the token is good")
    })
    @Parameter(in = ParameterIn.HEADER, name = HttpHeaders.ACCEPT_LANGUAGE,
            description = NEWCOMER_LANGUAGE)
    @PostMapping("/social")
    TokenResponse social(@Valid @RequestBody SocialLoginRequest body,
                         @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage,
                         HttpServletRequest request,
                         HttpServletResponse response) {
        return issue(authService.loginWithSocial(body.provider(), body.idToken(), Language.preferredIn(acceptLanguage)),
                request, response);
    }

    @Operation(summary = "Request a 6-digit sign-in code by email",
            description = "Always responds 200 regardless of whether an account exists, to avoid leaking account "
                    + "existence. Every new code retires the previous one and starts its own five attempts; a "
                    + "code lives ten minutes, and an address gets at most one a minute.")
    @Parameter(in = ParameterIn.HEADER, name = HttpHeaders.ACCEPT_LANGUAGE,
            description = "Language of the email for an address with no account yet (pl or en, default en). "
                    + "An existing account always gets its own language.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "503", description = MAIL_UNAVAILABLE)
    })
    @PostMapping("/email/start")
    @ResponseStatus(HttpStatus.OK)
    void startEmailCode(@Valid @RequestBody EmailCodeStartRequest body,
                        @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        authService.startEmailCode(body.email(), Language.preferredIn(acceptLanguage));
    }

    @Operation(summary = "Exchange an emailed 6-digit code for tokens",
            description = "Verifies the code against the email and returns access and refresh tokens.")
    @Parameter(in = ParameterIn.HEADER, name = RefreshCookie.TRANSPORT_HEADER,
            description = "Set to \"cookie\" to receive the refresh token as an HttpOnly cookie")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Code is invalid, expired or too many attempts"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @Parameter(in = ParameterIn.HEADER, name = HttpHeaders.ACCEPT_LANGUAGE,
            description = NEWCOMER_LANGUAGE)
    @PostMapping("/email/verify")
    TokenResponse verifyEmailCode(@Valid @RequestBody EmailCodeVerifyRequest body,
                                  @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false)
                                  String acceptLanguage,
                                  HttpServletRequest request,
                                  HttpServletResponse response) {
        return issue(authService.verifyEmailCode(body.email(), body.code(), Language.preferredIn(acceptLanguage)),
                request, response);
    }

    @Operation(summary = "Refresh tokens",
            description = "Rotates the refresh token (reuse is detected) and returns a new pair. The token is "
                    + "taken from the HttpOnly cookie when one is present, otherwise from the body, so a "
                    + "browser sends no body at all and a native app keeps sending one.")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Refresh token is missing, invalid, expired or "
                    + "reused. \"reason\" is ACCOUNT_DELETED when the token belongs to an account that was "
                    + "deleted, so a second device can say why the session ended; no reason otherwise"),
            @ApiResponse(responseCode = "403", description = "\"reason\" is ACCOUNT_SUSPENDED when the token "
                    + "belongs to a suspended account")
    })
    @Parameter(in = ParameterIn.HEADER, name = REFRESH_TRACE_HEADER,
            description = "Optional trace of the refresh, \"<launch id>.<refresh id>.<attempt>\", logged with the "
                    + "User-Agent so a retry by the network stack can be told from a second refresh of the app")
    @PostMapping("/refresh")
    TokenResponse refresh(@RequestBody(required = false) RefreshRequest body,
                          @RequestHeader(value = REFRESH_TRACE_HEADER, required = false) String trace,
                          @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String agent,
                          HttpServletRequest request,
                          HttpServletResponse response) {
        log.info("Refresh requested: trace={} agent={}", traceOf(trace), agentOf(agent));
        return issue(new LoginResult(authService.refresh(presentedToken(body, request)), false), request, response);
    }

    @Operation(summary = "Log out",
            description = "Revokes the refresh token and clears the cookie when one was used.")
    @ApiResponse(responseCode = "401", description = "No refresh token in either the cookie or the body")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@RequestBody(required = false) RefreshRequest body,
                HttpServletRequest request,
                HttpServletResponse response) {
        authService.logout(presentedToken(body, request));
        if (refreshCookie.present(request)) {
            response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.clear().toString());
        }
    }

    private static String traceOf(String trace) {
        if (trace == null) {
            return "-";
        }
        return TRACE.matcher(trace).matches() ? trace : "invalid";
    }

    private static String agentOf(String agent) {
        if (agent == null) {
            return "-";
        }
        String printable = UNPRINTABLE.matcher(agent).replaceAll("?");
        return printable.length() > AGENT_LIMIT ? printable.substring(0, AGENT_LIMIT) : printable;
    }

    private TokenResponse issue(LoginResult login, HttpServletRequest request, HttpServletResponse response) {
        AuthTokens tokens = login.tokens();
        if (!refreshCookie.wanted(request) && !refreshCookie.present(request)) {
            return TokenResponse.from(tokens, login.newUser());
        }
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.issue(tokens.refreshToken()).toString());
        return TokenResponse.inCookie(tokens, login.newUser());
    }

    private String presentedToken(RefreshRequest body, HttpServletRequest request) {
        return refreshCookie.read(request)
                .or(() -> java.util.Optional.ofNullable(body).map(RefreshRequest::refreshToken))
                .filter(token -> !token.isBlank())
                .orElseThrow(() -> new InvalidCredentialsException("No refresh token supplied"));
    }
}
