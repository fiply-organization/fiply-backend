package com.fiply.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthRateLimitFilterTest {

    @Mock
    StringRedisTemplate redis;

    private AuthRateLimitFilter filter() {
        return new AuthRateLimitFilter(redis, new ObjectMapper(),
                new AuthRateLimitProperties(2, Duration.ofSeconds(60)));
    }

    @SuppressWarnings("unchecked")
    private void countReturns(Long count) {
        when(redis.execute(any(RedisScript.class), any(List.class), anyString())).thenReturn(count);
    }

    @SuppressWarnings("unchecked")
    private void countThrows() {
        when(redis.execute(any(RedisScript.class), any(List.class), anyString()))
                .thenThrow(new RuntimeException("redis down"));
    }

    private static MockHttpServletRequest authPost() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/social");
        request.setRemoteAddr("1.2.3.4");
        return request;
    }

    @Test
    void underLimit_passesThrough() throws Exception {
        countReturns(1L);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(authPost(), response, chain);

        verify(chain).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void overLimit_answersWithAProblemDetail() throws Exception {
        countReturns(3L);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(authPost(), response, chain);

        verify(chain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getContentType()).startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        JsonNode body = new ObjectMapper().readTree(response.getContentAsString());
        assertThat(body.get("status").asInt()).isEqualTo(429);
        assertThat(body.get("title").asString()).isEqualTo("Too Many Requests");
        assertThat(body.get("detail").asString()).isEqualTo("Too many requests");
        assertThat(response.getHeader("Retry-After"))
                .as("without this the screen can only say something went wrong; with it there is a "
                        + "countdown, and a header survives whatever the body serializer is configured to do")
                .isNotNull();
        assertThat(Long.parseLong(response.getHeader("Retry-After")))
                .isPositive()
                .isLessThanOrEqualTo(Duration.ofSeconds(60).toSeconds());
    }

    @Test
    void invitingByNicknameIsLimitedSoNicknamesCannotBeGuessedInBulk() throws Exception {
        countReturns(3L);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/me/friends/by-login");
        request.setRemoteAddr("1.2.3.4");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isNotNull();
    }

    @Test
    void aPercentEncodedAuthPathIsLimitedLikeThePlainOne() throws Exception {
        countReturns(3L);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/%61uth/email/start");
        request.setRemoteAddr("1.2.3.4");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain, never()).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(429);
    }

    @Test
    void aGetOnAnAuthPathIsLimitedToo() throws Exception {
        countReturns(3L);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/social");
        request.setRemoteAddr("1.2.3.4");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain, never()).doFilter(any(), any());
        assertThat(response.getStatus())
                .as("the first GET under /api/auth must not be born without a limit")
                .isEqualTo(429);
    }

    @Test
    void aCorsPreflightDoesNotSpendTheBudget() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/auth/social");
        request.setRemoteAddr("1.2.3.4");
        request.addHeader("Origin", "http://localhost:3000");
        request.addHeader("Access-Control-Request-Method", "POST");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain).doFilter(any(), any());
        assertThat(response.getStatus())
                .as("a browser sends one before every POST; counting it would halve the real budget")
                .isEqualTo(200);
    }

    @Test
    void refreshIsNotLimitedPerAddressBecauseCarrierNatPutsWholeCitiesBehindOne() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/refresh");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain).doFilter(any(), any());
        verifyNoInteractions(redis);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void nonAuthPost_isNotLimited() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/sports");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(request, response, chain);

        verify(chain).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void redisFailure_failsOpen() throws Exception {
        countThrows();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter().doFilter(authPost(), response, chain);

        verify(chain).doFilter(any(), any());
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void anIpv6ClientIsCountedByItsWholeSlash64SoRotatingAddressesDoesNotHelp() {
        assertThat(AuthRateLimitFilter.clientKey("2a02:a311:4000:1:aaaa:bbbb:cccc:1"))
                .isEqualTo(AuthRateLimitFilter.clientKey("2a02:a311:4000:1:ffff:0:0:2"))
                .isEqualTo("2a02a31140000001::/64");
        assertThat(AuthRateLimitFilter.clientKey("2a02:a311:4000:2::1"))
                .as("the next network is somebody else")
                .isNotEqualTo(AuthRateLimitFilter.clientKey("2a02:a311:4000:1::1"));
        assertThat(AuthRateLimitFilter.clientKey("203.0.113.7")).isEqualTo("203.0.113.7");
    }
}
