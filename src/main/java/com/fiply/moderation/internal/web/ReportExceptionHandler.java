package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.ReportLimitException;
import com.fiply.moderation.internal.ReportNotFoundException;
import com.fiply.moderation.internal.SelfReportException;
import com.fiply.moderation.internal.UnknownPlayerException;
import com.fiply.moderation.internal.WarningNotFoundException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {ReportController.class, AdminReportController.class,
        WarningController.class, AdminWarningController.class})
class ReportExceptionHandler {

    @ExceptionHandler({UnknownPlayerException.class, ReportNotFoundException.class, WarningNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ReportLimitException.class)
    ResponseEntity<ProblemDetail> handleLimit(ReportLimitException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        problem.setProperty("reason", "REPORT_LIMIT_REACHED");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, e.retryAfter().toSeconds())))
                .body(problem);
    }

    @ExceptionHandler(SelfReportException.class)
    ProblemDetail handleSelfReport(SelfReportException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
