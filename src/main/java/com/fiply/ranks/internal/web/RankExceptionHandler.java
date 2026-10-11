package com.fiply.ranks.internal.web;

import com.fiply.ranks.internal.RankNotVisibleException;
import com.fiply.ranks.internal.UnknownRankSportException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {RankController.class, PlayerRankController.class})
class RankExceptionHandler {

    @ExceptionHandler(RankNotVisibleException.class)
    ProblemDetail handleNotVisible(RankNotVisibleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(UnknownRankSportException.class)
    ProblemDetail handleUnknownSport(UnknownRankSportException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
