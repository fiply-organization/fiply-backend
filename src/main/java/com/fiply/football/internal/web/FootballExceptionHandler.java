package com.fiply.football.internal.web;

import com.fiply.football.internal.BracketPathRejectedException;
import com.fiply.football.internal.FixtureResultNotFoundException;
import com.fiply.football.internal.ResultNotOverridableException;
import com.fiply.football.internal.sync.SyncJobBusyException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {SportController.class, CompetitionController.class, FixtureController.class,
        AdminSyncController.class, AdminBracketPathController.class, AdminFixtureResultController.class})
class FootballExceptionHandler {

    @ExceptionHandler({FixtureNotFoundException.class, SportNotFoundException.class, SyncJobNotFoundException.class,
            SeasonNotFoundException.class, BracketPathNotFoundException.class, FixtureResultNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({NotAPlayerMarketException.class, NotATeamMarketException.class,
            SyncJobTakesNoLimitsException.class})
    ProblemDetail handleBadRequest(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(BracketPathRejectedException.class)
    ProblemDetail handleRejectedPath(BracketPathRejectedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }

    @ExceptionHandler({SyncJobBusyException.class, ResultNotOverridableException.class})
    ProblemDetail handleConflict(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }
}
