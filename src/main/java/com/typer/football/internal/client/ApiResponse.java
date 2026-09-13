package com.typer.football.internal.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;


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

    public Set<String> errorKeys() {
        if (!(errors instanceof Map<?, ?> map)) {
            return Set.of();
        }
        return map.keySet().stream()
                .filter(Objects::nonNull)
                .map(key -> String.valueOf(key).toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
    }

    public String errorsAsString() {
        return String.valueOf(errors);
    }
}
