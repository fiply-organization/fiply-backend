package com.typer.football.internal.client.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

@Slf4j
class ApiFootballLoggingInterceptor implements ClientHttpRequestInterceptor {

    private static final int MINUTE_QUOTA_WARN_THRESHOLD = 3;
    private static final int DAY_QUOTA_WARN_THRESHOLD = 10;

    @Override
    public ClientHttpResponse intercept(HttpRequest request,
                                        byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        log.debug("API-Football -> {} {}", request.getMethod(), request.getURI());
        ClientHttpResponse response = execution.execute(request, body);
        HttpHeaders headers = response.getHeaders();
        String minuteRemaining = headers.getFirst("X-RateLimit-Remaining");
        String minuteLimit = headers.getFirst("X-RateLimit-Limit");
        String dayRemaining = headers.getFirst("x-ratelimit-requests-remaining");
        String dayLimit = headers.getFirst("x-ratelimit-requests-limit");

        if (runningOut(minuteRemaining, MINUTE_QUOTA_WARN_THRESHOLD)
                || runningOut(dayRemaining, DAY_QUOTA_WARN_THRESHOLD)) {
            log.warn("API-Football quota nearly exhausted (minute {}/{}, day {}/{}) — exceeding the per-minute "
                            + "limit can get the key blocked by their firewall, so back off instead of retrying",
                    minuteRemaining, minuteLimit, dayRemaining, dayLimit);
        } else {
            log.debug("API-Football <- {} (minute {}/{}, day {}/{})",
                    response.getStatusCode(), minuteRemaining, minuteLimit, dayRemaining, dayLimit);
        }
        return response;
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
