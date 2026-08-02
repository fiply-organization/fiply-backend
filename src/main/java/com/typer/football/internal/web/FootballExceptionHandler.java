package com.typer.football.internal.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {SportController.class, CompetitionController.class, FixtureController.class})
class FootballExceptionHandler {

    @ExceptionHandler(FixtureNotFoundException.class)
    ResponseEntity<ApiError> handleFixtureNotFound(FixtureNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of(HttpStatus.NOT_FOUND.value(), "Not Found", e.getMessage()));
    }

    @ExceptionHandler(SportNotFoundException.class)
    ResponseEntity<ApiError> handleSportNotFound(SportNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of(HttpStatus.NOT_FOUND.value(), "Not Found", e.getMessage()));
    }
}
