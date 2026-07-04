package com.typer.users.internal.web;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
record ApiError(int status, String error, String message, List<String> details, OffsetDateTime timestamp) {

    static ApiError of(int status, String error, String message) {
        return new ApiError(status, error, message, List.of(), OffsetDateTime.now(ZoneId.systemDefault()));
    }

    static ApiError of(int status, String error, String message, List<String> details) {
        return new ApiError(status, error, message, details, OffsetDateTime.now(ZoneId.systemDefault()));
    }
}
