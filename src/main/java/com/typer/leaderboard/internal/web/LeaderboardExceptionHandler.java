package com.typer.leaderboard.internal.web;

import com.typer.leaderboard.internal.ConflictingScopeException;
import com.typer.leaderboard.internal.GroupNotVisibleException;
import com.typer.leaderboard.internal.InvalidCursorException;
import com.typer.leaderboard.internal.InvalidSeasonFilterException;
import com.typer.leaderboard.internal.SeasonNotTrackedException;
import com.typer.leaderboard.internal.UnknownLadderSportException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = LeaderboardController.class)
class LeaderboardExceptionHandler {

    @ExceptionHandler({GroupNotVisibleException.class, SeasonNotTrackedException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({InvalidCursorException.class, ConflictingScopeException.class,
            InvalidSeasonFilterException.class, UnknownLadderSportException.class})
    ProblemDetail handleBadRequest(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
