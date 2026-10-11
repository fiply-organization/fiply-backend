package com.fiply.leaderboard.internal.web;

import com.fiply.leaderboard.internal.ConflictingScopeException;
import com.fiply.leaderboard.internal.GroupNotVisibleException;
import com.fiply.leaderboard.internal.InvalidCursorException;
import com.fiply.leaderboard.internal.InvalidSeasonFilterException;
import com.fiply.leaderboard.internal.SeasonNotTrackedException;
import com.fiply.leaderboard.internal.UnknownLadderSportException;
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
