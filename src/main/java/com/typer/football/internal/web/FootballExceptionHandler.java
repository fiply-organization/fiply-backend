package com.typer.football.internal.web;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {SportController.class, CompetitionController.class, FixtureController.class})
class FootballExceptionHandler {

    @ExceptionHandler(FixtureNotFoundException.class)
    ProblemDetail handleFixtureNotFound(FixtureNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(SportNotFoundException.class)
    ProblemDetail handleSportNotFound(SportNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({NotAPlayerMarketException.class, NotATeamMarketException.class})
    ProblemDetail handleWrongPickerMarket(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
