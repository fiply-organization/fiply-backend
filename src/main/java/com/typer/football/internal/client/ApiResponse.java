package com.typer.football.internal.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Map;


@JsonIgnoreProperties(ignoreUnknown = true)
public record ApiResponse<T>(
        String get,
        Object parameters,
        Object errors,
        Integer results,
        Paging paging,
        T response
) {

    public static <T> ApiResponse<T> empty(String path) {
        return new ApiResponse<>(path, null, null, 0, null, null);
    }

    public boolean hasErrors() {
        return switch (errors) {
            case null -> false;
            case Map<?, ?> map -> !map.isEmpty();
            case List<?> list -> !list.isEmpty();
            default -> true;
        };
    }

    public String errorsAsString() {
        return String.valueOf(errors);
    }
}
