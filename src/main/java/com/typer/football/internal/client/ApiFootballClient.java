package com.typer.football.internal.client;

import com.typer.football.internal.client.dto.status.AccountStatus;
import com.typer.football.internal.client.exception.ApiFootballException;
import com.typer.football.internal.client.exception.ApiFootballRateLimitException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Component
@RequiredArgsConstructor
public class ApiFootballClient {

    private final RestClient apiFootballRestClient;

    public <T> ApiResponse<T> get(String path,
                                  MultiValueMap<String, String> query,
                                  ParameterizedTypeReference<ApiResponse<T>> type) {
        MultiValueMap<String, String> params = query != null ? query : new LinkedMultiValueMap<>();

        ApiResponse<T> body = apiFootballRestClient.get()
                .uri(uriBuilder -> uriBuilder.path(path).queryParams(params).build())
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    HttpStatusCode status = response.getStatusCode();
                    if (status.value() == 429) {
                        throw new ApiFootballRateLimitException("API-Football rate limit exceeded for " + path);
                    }
                    throw new ApiFootballException("API-Football HTTP error " + status + " for " + path);
                })
                .body(type);

        if (body == null) {
            throw new ApiFootballException("API-Football returned an empty body for " + path);
        }
        if (body.hasErrors()) {
            throw new ApiFootballException("API-Football returned errors for " + path + ": " + body.errorsAsString());
        }
        return body;
    }

    public AccountStatus status() {
        ApiResponse<AccountStatus> response = get("/status", null, new ParameterizedTypeReference<>() {
        });
        return response.response();
    }
}
