package com.typer.predictions.internal.web;

import com.typer.predictions.internal.FixtureNotFoundException;
import com.typer.predictions.internal.InvalidCursorException;
import com.typer.predictions.internal.InvalidPredictionException;
import com.typer.predictions.internal.PredictionLockedException;
import com.typer.predictions.internal.PredictionResultNotReadyException;
import com.typer.predictions.internal.PredictionsNotVisibleException;
import com.typer.predictions.internal.UserNotVisibleException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = PredictionController.class)
class PredictionExceptionHandler {

    @ExceptionHandler({FixtureNotFoundException.class, PredictionResultNotReadyException.class,
            UserNotVisibleException.class})
    ResponseEntity<ApiError> handleNotFound(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ApiError.of(HttpStatus.NOT_FOUND.value(), "Not Found", e.getMessage()));
    }

    @ExceptionHandler(PredictionsNotVisibleException.class)
    ResponseEntity<ApiError> handleNotVisibleYet(PredictionsNotVisibleException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiError.of(HttpStatus.FORBIDDEN.value(), "Forbidden", e.getMessage()));
    }

    @ExceptionHandler(InvalidCursorException.class)
    ResponseEntity<ApiError> handleInvalidCursor(InvalidCursorException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiError.of(HttpStatus.BAD_REQUEST.value(), "Bad Request", e.getMessage()));
    }

    @ExceptionHandler(PredictionLockedException.class)
    ResponseEntity<ApiError> handleLocked(PredictionLockedException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of(HttpStatus.CONFLICT.value(), "Conflict", e.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> handleConcurrentConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of(HttpStatus.CONFLICT.value(), "Conflict", "Prediction was updated concurrently, please retry"));
    }

    @ExceptionHandler(InvalidPredictionException.class)
    ResponseEntity<ApiError> handleInvalid(InvalidPredictionException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                .body(ApiError.of(HttpStatus.UNPROCESSABLE_CONTENT.value(), "Unprocessable Content", e.getMessage()));
    }
}
