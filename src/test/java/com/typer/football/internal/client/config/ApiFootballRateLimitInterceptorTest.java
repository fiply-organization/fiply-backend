package com.typer.football.internal.client.config;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.mock.http.client.MockClientHttpResponse;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class ApiFootballRateLimitInterceptorTest {

    private static final Duration INTERVAL = Duration.ofMillis(60);

    private MockClientHttpRequest request() {
        return new MockClientHttpRequest(HttpMethod.GET, URI.create("https://api.test/fixtures"));
    }

    private static ClientHttpResponse response(String minuteRemaining) {
        MockClientHttpResponse response = new MockClientHttpResponse(new byte[0], HttpStatus.OK);
        if (minuteRemaining != null) {
            response.getHeaders().add("X-RateLimit-Remaining", minuteRemaining);
            response.getHeaders().add("X-RateLimit-Limit", "300");
        }
        return response;
    }

    private final ApiFootballQuota quota = new ApiFootballQuota();

    private long millisFor(int calls, String minuteRemaining) throws IOException {
        ApiFootballRateLimitInterceptor interceptor = new ApiFootballRateLimitInterceptor(INTERVAL, quota);
        Instant start = Instant.now();
        for (int i = 0; i < calls; i++) {
            interceptor.intercept(request(), new byte[0], (req, body) -> response(minuteRemaining));
        }
        return Duration.between(start, Instant.now()).toMillis();
    }

    @Test
    void burstIsSpacedOutInsteadOfFiredAtFullSpeed() throws IOException {
        long elapsed = millisFor(5, "200");

        assertThat(elapsed).isGreaterThanOrEqualTo(4 * INTERVAL.toMillis());
    }

    @Test
    void firstRequestIsNotDelayed() throws IOException {
        assertThat(millisFor(1, "200")).isLessThan(INTERVAL.toMillis());
    }

    @Test
    void missingRateLimitHeadersDoNotBlockTheClient() throws IOException {
        assertThat(millisFor(2, null)).isLessThan(Duration.ofSeconds(5).toMillis());
    }

    @Test
    void unparsableRateLimitHeaderIsIgnored() throws IOException {
        assertThat(millisFor(2, "not-a-number")).isLessThan(Duration.ofSeconds(5).toMillis());
    }

    @Test
    void theObservedQuotaIsRecordedForTheHealthEndpoint() throws IOException {
        millisFor(1, "271");

        assertThat(quota.latest()).hasValueSatisfying(snapshot -> {
            assertThat(snapshot.minuteRemaining()).isEqualTo(271);
            assertThat(snapshot.minuteLimit()).isEqualTo(300);
        });
    }

    @Test
    void aResponseWithoutQuotaHeadersDoesNotWipeWhatWeAlreadyKnow() throws IOException {
        millisFor(1, "271");
        millisFor(1, null);

        assertThat(quota.latest()).hasValueSatisfying(snapshot ->
                assertThat(snapshot.minuteRemaining()).isEqualTo(271));
    }

    @Test
    void backOffTargetLandsJustInsideTheFollowingMinute() {
        Instant now = Instant.parse("2026-09-13T10:17:42Z");

        Instant resume = ApiFootballRateLimitInterceptor.nextMinuteBoundary(now);

        assertThat(resume).isEqualTo(Instant.parse("2026-09-13T10:18:01Z"));
        assertThat(resume).isAfter(now.truncatedTo(ChronoUnit.MINUTES).plus(Duration.ofMinutes(1)));
    }

    @Test
    void backOffTargetSkipsTheCurrentMinuteEvenOnAnExactBoundary() {
        Instant resume = ApiFootballRateLimitInterceptor.nextMinuteBoundary(Instant.parse("2026-09-13T10:17:00Z"));

        assertThat(resume).isEqualTo(Instant.parse("2026-09-13T10:18:01Z"));
    }
}
