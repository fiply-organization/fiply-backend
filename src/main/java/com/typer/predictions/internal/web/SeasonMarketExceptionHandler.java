package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionNotFoundException;
import com.typer.predictions.internal.InvalidPredictionException;
import com.typer.predictions.internal.SeasonMarketClosedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = SeasonMarketController.class)
class SeasonMarketExceptionHandler {

    @ExceptionHandler(CompetitionNotFoundException.class)
    ResponseEntity<ApiError> handleNotFound(CompetitionNotFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of(HttpStatus.NOT_FOUND.value(), "Not Found", e.getMessage()));
    }

    @ExceptionHandler(SeasonMarketClosedException.class)
    ResponseEntity<ApiError> handleClosed(SeasonMarketClosedException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of(HttpStatus.CONFLICT.value(), "Conflict", e.getMessage()));
    }

    @ExceptionHandler(InvalidPredictionException.class)
    ResponseEntity<ApiError> handleInvalid(InvalidPredictionException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(ApiError.of(HttpStatus.UNPROCESSABLE_CONTENT.value(), "Unprocessable Content", e.getMessage()));
    }
}
