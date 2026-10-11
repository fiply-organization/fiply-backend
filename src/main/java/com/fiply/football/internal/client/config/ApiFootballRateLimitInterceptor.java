package com.fiply.football.internal.client.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.locks.ReentrantLock;

@Slf4j
class ApiFootballRateLimitInterceptor implements ClientHttpRequestInterceptor {

    private static final int MINUTE_QUOTA_FLOOR = 3;
    private static final int DAY_QUOTA_WARN_THRESHOLD = 10;
    private static final Duration MAX_PARK = Duration.ofSeconds(75);
    private static final long RESUME_MARGIN_SECONDS = 1;

    private final Duration minInterval;
    private final ApiFootballQuota quota;
    private final ReentrantLock lock = new ReentrantLock(true);
    private Instant nextSlot = Instant.EPOCH;

    ApiFootballRateLimitInterceptor(Duration minInterval, ApiFootballQuota quota) {
        this.minInterval = minInterval;
        this.quota = quota;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request,
                                        byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        awaitSlot();
        log.debug("API-Football -> {} {}", request.getMethod(), request.getURI());
        ClientHttpResponse response = execution.execute(request, body);
        HttpHeaders headers = response.getHeaders();
        String minuteRemaining = headers.getFirst("X-RateLimit-Remaining");
        String minuteLimit = headers.getFirst("X-RateLimit-Limit");
        String dayRemaining = headers.getFirst("x-ratelimit-requests-remaining");
        String dayLimit = headers.getFirst("x-ratelimit-requests-limit");
        quota.observe(dayRemaining, dayLimit, minuteRemaining, minuteLimit);

        if (runningOut(minuteRemaining, MINUTE_QUOTA_FLOOR)) {
            backOffToNextMinute();
            log.warn("API-Football minute quota down to {}/{} — pausing until the next minute; exceeding it can get "
                    + "the key blocked by their firewall", minuteRemaining, minuteLimit);
        } else if (runningOut(dayRemaining, DAY_QUOTA_WARN_THRESHOLD)) {
            log.warn("API-Football daily quota nearly exhausted ({}/{})", dayRemaining, dayLimit);
        } else {
            log.debug("API-Football <- {} (minute {}/{}, day {}/{})",
                    response.getStatusCode(), minuteRemaining, minuteLimit, dayRemaining, dayLimit);
        }
        return response;
    }

    private void awaitSlot() throws IOException {
        Instant wakeAt;
        lock.lock();
        try {
            Instant now = Instant.now();
            Instant slot = nextSlot.isAfter(now) ? nextSlot : now;
            nextSlot = slot.plus(minInterval);
            wakeAt = slot;
        } finally {
            lock.unlock();
        }
        sleepUntil(wakeAt);
    }

    static Instant nextMinuteBoundary(Instant now) {
        return now.truncatedTo(ChronoUnit.MINUTES)
                .plus(Duration.ofMinutes(1))
                .plusSeconds(RESUME_MARGIN_SECONDS);
    }

    private void backOffToNextMinute() {
        Instant resume = nextMinuteBoundary(Instant.now());
        lock.lock();
        try {
            if (resume.isAfter(nextSlot)) {
                nextSlot = resume;
            }
        } finally {
            lock.unlock();
        }
    }

    private static void sleepUntil(Instant wakeAt) throws IOException {
        Duration wait = Duration.between(Instant.now(), wakeAt);
        if (wait.isNegative() || wait.isZero()) {
            return;
        }
        if (wait.compareTo(MAX_PARK) > 0) {
            wait = MAX_PARK;
        }
        try {
            Thread.sleep(wait);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while pacing API-Football requests", e);
        }
    }

    private static boolean runningOut(String remaining, int threshold) {
        if (remaining == null || remaining.isBlank()) {
            return false;
        }
        try {
            return Integer.parseInt(remaining.trim()) <= threshold;
        } catch (NumberFormatException ignored) {
            return false;
        }
    }
}
