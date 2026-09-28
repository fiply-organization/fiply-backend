package com.typer.users.internal.web;

import com.typer.shared.LogMasking;
import com.typer.users.internal.AccountDeletionRefusedException;
import com.typer.users.internal.EmailChangeRefusedException;
import com.typer.users.internal.ExportLinkNotFoundException;
import com.typer.users.internal.ExportRequestedTooSoonException;
import com.typer.users.internal.InvalidAccountUpdateException;
import com.typer.users.internal.LoginChangeTooSoonException;
import com.typer.users.internal.SignUpNotAbandonableException;
import com.typer.users.internal.identity.exception.IdentityConflictException;
import com.typer.users.internal.identity.TooManyCodeRequestsException;
import com.typer.users.internal.identity.exception.IdentityProviderException;
import com.typer.users.internal.identity.exception.InvalidCredentialsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = AuthController.class)
class AuthExceptionHandler {

    @ExceptionHandler(InvalidCredentialsException.class)
    ProblemDetail handleInvalidCredentials(InvalidCredentialsException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
        if (e.attemptsLeft() != null) {
            problem.setProperty("attemptsLeft", e.attemptsLeft());
        }
        if (e.codeExpired() != null) {
            problem.setProperty("codeExpired", e.codeExpired());
        }
        return problem;
    }

    @ExceptionHandler(TooManyCodeRequestsException.class)
    ResponseEntity<ProblemDetail> handleTooManyCodeRequests(TooManyCodeRequestsException e) {
        long retryAfter = Math.max(1, e.retryAfter().toSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter))
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage()));
    }

    @ExceptionHandler(InvalidAccountUpdateException.class)
    ProblemDetail handleInvalidUpdate(InvalidAccountUpdateException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }

    @ExceptionHandler(IdentityConflictException.class)
    ProblemDetail handleConflict(IdentityConflictException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(LoginChangeTooSoonException.class)
    ProblemDetail handleLoginChangeTooSoon(LoginChangeTooSoonException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "LOGIN_CHANGE_TOO_SOON");
        problem.setProperty("changeableFrom", e.changeableFrom());
        return problem;
    }

    @ExceptionHandler(EmailChangeRefusedException.class)
    ProblemDetail handleEmailChangeRefused(EmailChangeRefusedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", e.reason().name());
        return problem;
    }

    @ExceptionHandler(ExportRequestedTooSoonException.class)
    ResponseEntity<ProblemDetail> handleExportTooSoon(ExportRequestedTooSoonException e) {
        long retryAfter = Math.max(1, e.retryAfter().toSeconds());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter))
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage()));
    }

    @ExceptionHandler(ExportLinkNotFoundException.class)
    ProblemDetail handleExportLinkNotFound(ExportLinkNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(SignUpNotAbandonableException.class)
    ProblemDetail handleSignUpNotAbandonable(SignUpNotAbandonableException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", e.reason().name());
        return problem;
    }

    @ExceptionHandler(AccountDeletionRefusedException.class)
    ProblemDetail handleDeletionRefused(AccountDeletionRefusedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "GROUPS_TO_HAND_OVER");
        problem.setProperty("groups", e.groups());
        return problem;
    }

    @ExceptionHandler(MailException.class)
    ProblemDetail handleMail(MailException e) {
        log.error("Email code could not be sent: {}", LogMasking.describe(e));
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "The code could not be sent right now, ask for a new one in a moment");
    }

    @ExceptionHandler(IdentityProviderException.class)
    ProblemDetail handleProvider(IdentityProviderException e) {
        log.error("Identity provider error: {}", LogMasking.apply(e.getMessage()));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Identity provider is currently unavailable");
    }
}
