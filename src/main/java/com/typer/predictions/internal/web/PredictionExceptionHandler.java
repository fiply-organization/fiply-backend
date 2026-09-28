package com.typer.predictions.internal.web;

import com.typer.predictions.internal.CompetitionNotFoundException;
import com.typer.predictions.internal.FixtureNotFoundException;
import com.typer.predictions.internal.InvalidCursorException;
import com.typer.predictions.internal.InvalidPredictionException;
import com.typer.predictions.internal.PredictionLockedException;
import com.typer.predictions.internal.PredictionResultNotReadyException;
import com.typer.predictions.internal.PredictionsNotVisibleException;
import com.typer.predictions.internal.SeasonMarketClosedException;
import com.typer.predictions.internal.SeasonMarketNotOpenException;
import com.typer.predictions.internal.UnknownSportException;
import com.typer.predictions.internal.UnknownGroupException;
import com.typer.predictions.internal.UserNotVisibleException;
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

    @ExceptionHandler({PredictionLockedException.class, SeasonMarketClosedException.class,
            SeasonMarketNotOpenException.class})
    ProblemDetail handleConflict(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleConcurrentConflict() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Prediction was updated concurrently, please retry");
    }

    @ExceptionHandler(InvalidPredictionException.class)
    ProblemDetail handleInvalid(InvalidPredictionException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
