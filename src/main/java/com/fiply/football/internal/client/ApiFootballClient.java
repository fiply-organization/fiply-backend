package com.fiply.football.internal.client;

import com.fiply.football.internal.client.config.ApiFootballProperties;
import com.fiply.football.internal.client.dto.status.AccountStatus;
import com.fiply.football.internal.client.exception.ApiFootballAccessException;
import com.fiply.football.internal.client.exception.ApiFootballException;
import com.fiply.football.internal.client.exception.ApiFootballRateLimitException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class ApiFootballClient {

    private static final String PAGE_PARAM = "page";
    private static final Set<String> QUOTA_ERROR_KEYS = Set.of("ratelimit", "requests");
    private static final Set<String> ACCESS_ERROR_KEYS = Set.of("token", "plan", "subscription");

    private final RestClient apiFootballRestClient;
    private final ApiFootballProperties properties;

    public <T> ApiResponse<T> get(String path,
                                  MultiValueMap<String, String> query,
                                  ParameterizedTypeReference<ApiResponse<T>> type) {
        MultiValueMap<String, String> params = query != null ? query : new LinkedMultiValueMap<>();

        ResponseEntity<ApiResponse<T>> entity = apiFootballRestClient.get()
                .uri(uriBuilder -> uriBuilder.path(path).queryParams(params).build())
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    HttpStatusCode status = response.getStatusCode();
                    if (status.value() == 429) {
                        throw new ApiFootballRateLimitException("API-Football rate limit exceeded for " + path);
                    }
                    throw new ApiFootballException("API-Football HTTP error " + status + " for " + path);
                })
                .toEntity(type);

        if (entity.getStatusCode().value() == HttpStatus.NO_CONTENT.value()) {
            return ApiResponse.empty(path);
        }

        ApiResponse<T> body = entity.getBody();
        if (body == null) {
            throw new ApiFootballException("API-Football returned an empty body for " + path);
        }
        if (body.hasErrors()) {
            throw envelopeFailure(path, body);
        }
        return body;
    }

    private static ApiFootballException envelopeFailure(String path, ApiResponse<?> body) {
        String detail = "API-Football returned errors for " + path + ": " + body.errorsAsString();
        Set<String> keys = body.errorKeys();
        if (!Collections.disjoint(keys, QUOTA_ERROR_KEYS)) {
            return new ApiFootballRateLimitException(detail);
        }
        if (!Collections.disjoint(keys, ACCESS_ERROR_KEYS)) {
            return new ApiFootballAccessException(detail);
        }
        return new ApiFootballException(detail);
    }

    public <T> List<T> getAllPages(String path,
                                   MultiValueMap<String, String> query,
                                   ParameterizedTypeReference<ApiResponse<List<T>>> type) {
        List<T> collected = new ArrayList<>();
        int page = 1;
        int totalPages = collect(collected, get(path, query, type));
        while (page < totalPages && page < properties.maxPages()) {
            page++;
            totalPages = collect(collected, get(path, withPage(query, page), type));
        }

        if (totalPages > properties.maxPages()) {
            log.warn("API-Football reported {} pages for {} but only {} were fetched, data is incomplete — raise apifootball.max-pages",
                    totalPages, path, properties.maxPages());
        }
        return List.copyOf(collected);
    }

    public AccountStatus status() {
        ApiResponse<AccountStatus> response = get("/status", null, new ParameterizedTypeReference<>() {
        });
        return response.response();
    }

    private <T> int collect(List<T> collected, ApiResponse<List<T>> body) {
        if (body.response() != null) {
            collected.addAll(body.response());
        }
        return pageCount(body.paging());
    }

    private MultiValueMap<String, String> withPage(MultiValueMap<String, String> query, int page) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        if (query != null) {
            params.addAll(query);
        }
        params.set(PAGE_PARAM, String.valueOf(page));
        return params;
    }

    private int pageCount(Paging paging) {
        if (paging == null || paging.total() == null || paging.total() < 1) {
            return 1;
        }
        return paging.total();
    }
}
