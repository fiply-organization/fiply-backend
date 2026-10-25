package com.fiply.config;

import com.fiply.config.logging.RequestContextConverter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RequestIdFilterTest {

    private static final String CADDY_ID = "0b6c1f3e-5a43-4c4e-9d0e-3c2a1b7f9e10";

    @Test
    void theProxyIdIsKeptForTheLogAndEchoedToTheClient() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/sports");
        request.addHeader(RequestIdFilter.HEADER, CADDY_ID);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> seen.set(MDC.get(RequestContextConverter.REQUEST_ID));

        new RequestIdFilter().doFilter(request, response, chain);

        assertThat(seen.get()).isEqualTo(CADDY_ID);
        assertThat(response.getHeader(RequestIdFilter.HEADER)).isEqualTo(CADDY_ID);
        assertThat(MDC.get(RequestContextConverter.REQUEST_ID)).isNull();
    }

    @Test
    void anIdThatCouldForgeALogLineIsReplaced() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/sports");
        request.addHeader(RequestIdFilter.HEADER, "abc\n2026-10-25 ERROR forged");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new RequestIdFilter().doFilter(request, response, (req, res) -> { });

        assertThat(response.getHeader(RequestIdFilter.HEADER))
                .doesNotContain("forged")
                .matches("[0-9a-f-]{36}");
    }

    @Test
    void theUserIdComesFromTheTokenSubjectAndIsClearedAfterwards() throws Exception {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("7d3f0c1e-1111-2222-3333-444455556666").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        AtomicReference<String> seen = new AtomicReference<>();
        try {
            new UserIdLogContextFilter().doFilter(new MockHttpServletRequest("GET", "/api/me/rank"),
                    new MockHttpServletResponse(),
                    (req, res) -> seen.set(MDC.get(RequestContextConverter.USER_ID)));
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertThat(seen.get()).isEqualTo("7d3f0c1e-1111-2222-3333-444455556666");
        assertThat(MDC.get(RequestContextConverter.USER_ID)).isNull();
    }
}
