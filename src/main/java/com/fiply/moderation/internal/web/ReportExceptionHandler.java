package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.ReportNotFoundException;
import com.fiply.moderation.internal.SelfReportException;
import com.fiply.moderation.internal.UnknownPlayerException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {ReportController.class, AdminReportController.class})
class ReportExceptionHandler {

    @ExceptionHandler({UnknownPlayerException.class, ReportNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(SelfReportException.class)
    ProblemDetail handleSelfReport(SelfReportException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
