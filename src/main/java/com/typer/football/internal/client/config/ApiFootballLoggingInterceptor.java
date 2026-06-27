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

    @Override
    public ClientHttpResponse intercept(HttpRequest request,
                                        byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        log.debug("API-Football -> {} {}", request.getMethod(), request.getURI());
        ClientHttpResponse response = execution.execute(request, body);
        HttpHeaders headers = response.getHeaders();
        log.debug("API-Football <- {} (minute {}/{}, day {}/{})",
                response.getStatusCode(),
                headers.getFirst("X-RateLimit-Remaining"),
                headers.getFirst("X-RateLimit-Limit"),
                headers.getFirst("x-ratelimit-requests-remaining"),
                headers.getFirst("x-ratelimit-requests-limit"));
        return response;
    }
}
