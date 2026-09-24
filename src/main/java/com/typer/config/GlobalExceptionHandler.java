package com.typer.config;

import com.typer.shared.LogMasking;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.WebRequest;

import java.sql.SQLException;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
@Slf4j
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String VALIDATION_ERRORS_PROPERTY = "errors";
    private static final String UNIQUE_VIOLATION = "23505";

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        List<String> details = e.getBindingResult().getAllErrors().stream()
                .map(GlobalExceptionHandler::describe)
                .sorted()
                .toList();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty(VALIDATION_ERRORS_PROPERTY, details);
        return ResponseEntity.badRequest().body(problem);
    }

    private static String describe(ObjectError error) {
        String reason = error.getDefaultMessage() != null ? error.getDefaultMessage() : "is invalid";
        return error instanceof FieldError field ? field.getField() + ": " + reason : reason;
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleIntegrityViolation(DataIntegrityViolationException e, HttpServletRequest request) {
        if (!isUniqueViolation(e)) {
            return handleAnythingElse(e, request);
        }
        log.warn("Concurrent write refused on {} {}: {}", request.getMethod(), request.getRequestURI(),
                LogMasking.describe(e));
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The same change arrived twice at once; retry it");
    }

    private static boolean isUniqueViolation(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof DuplicateKeyException
                    || cause instanceof SQLException sql && UNIQUE_VIOLATION.equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleAnythingElse(Exception e, HttpServletRequest request) {
        log.error("Unhandled exception on {} {}{}{}", request.getMethod(), request.getRequestURI(),
                System.lineSeparator(), LogMasking.describe(e));
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong");
    }
}
