package com.fiply.predictions.internal.web;

import com.fiply.predictions.internal.CompetitionNotFoundException;
import com.fiply.predictions.internal.ContradictoryPicksException;
import com.fiply.predictions.internal.FixtureNotFoundException;
import com.fiply.predictions.internal.InvalidCursorException;
import com.fiply.predictions.internal.InvalidPredictionException;
import com.fiply.predictions.internal.NicknameRequiredException;
import com.fiply.predictions.internal.PredictionLockedException;
import com.fiply.predictions.internal.PredictionResultNotReadyException;
import com.fiply.predictions.internal.PredictionsNotVisibleException;
import com.fiply.predictions.internal.SeasonMarketClosedException;
import com.fiply.predictions.internal.SeasonMarketNotOpenException;
import com.fiply.predictions.internal.UnknownSportException;
import com.fiply.predictions.internal.UnknownGroupException;
import com.fiply.predictions.internal.UserNotVisibleException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = PredictionController.class)
class PredictionExceptionHandler {

    @ExceptionHandler({FixtureNotFoundException.class, PredictionResultNotReadyException.class,
            UserNotVisibleException.class, CompetitionNotFoundException.class,
            UnknownGroupException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(PredictionsNotVisibleException.class)
    ProblemDetail handleNotVisibleYet(PredictionsNotVisibleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler({InvalidCursorException.class, UnknownSportException.class})
    ProblemDetail handleBadRequest(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(NicknameRequiredException.class)
    ProblemDetail handleNicknameRequired(NicknameRequiredException e) {
        return conflict(e.getMessage(), "NICKNAME_REQUIRED");
    }

    @ExceptionHandler(PredictionLockedException.class)
    ProblemDetail handleLocked(PredictionLockedException e) {
        return conflict(e.getMessage(), "PREDICTION_LOCKED");
    }

    @ExceptionHandler(SeasonMarketClosedException.class)
    ProblemDetail handleMarketClosed(SeasonMarketClosedException e) {
        return conflict(e.getMessage(), "MARKET_CLOSED");
    }

    @ExceptionHandler(SeasonMarketNotOpenException.class)
    ProblemDetail handleMarketNotOpen(SeasonMarketNotOpenException e) {
        return conflict(e.getMessage(), "MARKET_NOT_OPEN");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleConcurrentConflict() {
        return conflict("Prediction was updated concurrently, please retry", "CONCURRENT_UPDATE");
    }

    @ExceptionHandler(InvalidPredictionException.class)
    ProblemDetail handleInvalid(InvalidPredictionException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
        if (e instanceof ContradictoryPicksException) {
            problem.setProperty("reason", "CONTRADICTORY_PICKS");
        }
        return problem;
    }

    private static ProblemDetail conflict(String detail, String reason) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail);
        problem.setProperty("reason", reason);
        return problem;
    }
}
