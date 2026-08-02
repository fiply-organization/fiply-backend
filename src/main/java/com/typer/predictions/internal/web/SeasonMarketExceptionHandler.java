package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionNotFoundException;
import com.typer.predictions.internal.InvalidPredictionException;
import com.typer.predictions.internal.SeasonMarketClosedException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = SeasonMarketController.class)
class SeasonMarketExceptionHandler {

    @ExceptionHandler(CompetitionNotFoundException.class)
    ProblemDetail handleNotFound(CompetitionNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(SeasonMarketClosedException.class)
    ProblemDetail handleClosed(SeasonMarketClosedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(InvalidPredictionException.class)
    ProblemDetail handleInvalid(InvalidPredictionException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
