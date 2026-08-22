package com.typer.users.internal.web;

import com.typer.shared.LogMasking;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.identity.exception.IdentityProviderException;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = AuthController.class)
class AuthExceptionHandler {

    private static final String VALIDATION_ERRORS_PROPERTY = "errors";

    @ExceptionHandler(InvalidCredentialsException.class)
    ProblemDetail handleInvalidCredentials(InvalidCredentialsException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(IdentityConflictException.class)
    ProblemDetail handleConflict(IdentityConflictException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(IdentityProviderException.class)
    ProblemDetail handleProvider(IdentityProviderException e) {
        log.error("Identity provider error: {}", LogMasking.apply(e.getMessage()));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Identity provider is currently unavailable");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException e) {
        List<String> details = e.getBindingResult().getFieldErrors().stream()
                .map(this::fieldMessage)
                .sorted()
                .toList();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty(VALIDATION_ERRORS_PROPERTY, details);
        return problem;
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception e) {
        log.error("Unexpected error in auth layer{}{}", System.lineSeparator(), LogMasking.describe(e));
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");
    }

    private String fieldMessage(FieldError fe) {
        String reason = fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "is invalid";
        return fe.getField() + ": " + reason;
    }
}
