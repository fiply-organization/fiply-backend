package com.fiply.users.internal.web;

import com.fiply.shared.LogMasking;
import com.fiply.users.internal.AccountDeletionRefusedException;
import com.fiply.users.internal.EmailChangeRefusedException;
import com.fiply.users.internal.ExportLinkNotFoundException;
import com.fiply.users.internal.AccountSuspendedException;
import com.fiply.users.internal.AdminActionRefusedException;
import com.fiply.users.internal.PlayerNotFoundException;
import com.fiply.users.internal.ExportRequestedTooSoonException;
import com.fiply.users.internal.IdentityLinkRefusedException;
import com.fiply.users.internal.InvalidAccountUpdateException;
import com.fiply.users.internal.LoginChangeTooSoonException;
import com.fiply.users.internal.identity.exception.IdentityConflictException;
import com.fiply.users.internal.identity.TooManyCodeRequestsException;
import com.fiply.users.internal.identity.exception.AccountDeletedException;
import com.fiply.users.internal.identity.exception.IdentityProviderException;
import com.fiply.users.internal.identity.exception.InvalidCredentialsException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Duration;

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

    @ExceptionHandler(AccountDeletedException.class)
    ProblemDetail handleDeleted(AccountDeletedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
        problem.setProperty("reason", "ACCOUNT_DELETED");
        return problem;
    }

    @ExceptionHandler(AdminActionRefusedException.class)
    ProblemDetail handleAdminRefused(AdminActionRefusedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", e.reason().name());
        return problem;
    }

    @ExceptionHandler(AccountSuspendedException.class)
    ProblemDetail handleSuspended(AccountSuspendedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "The account is suspended");
        problem.setProperty("reason", "ACCOUNT_SUSPENDED");
        return problem;
    }

    @ExceptionHandler(TooManyCodeRequestsException.class)
    ResponseEntity<ProblemDetail> handleTooManyCodeRequests(TooManyCodeRequestsException e) {
        return tooManyRequests(e.retryAfter(), e.getMessage());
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
        ProblemDetail problem = conflict(e.getMessage(), "LOGIN_CHANGE_TOO_SOON");
        problem.setProperty("changeableFrom", e.changeableFrom());
        return problem;
    }

    @ExceptionHandler(EmailChangeRefusedException.class)
    ProblemDetail handleEmailChangeRefused(EmailChangeRefusedException e) {
        return conflict(e.getMessage(), e.reason().name());
    }

    @ExceptionHandler(IdentityLinkRefusedException.class)
    ProblemDetail handleIdentityLinkRefused(IdentityLinkRefusedException e) {
        return conflict(e.getMessage(), e.reason().name());
    }

    @ExceptionHandler(ExportRequestedTooSoonException.class)
    ResponseEntity<ProblemDetail> handleExportTooSoon(ExportRequestedTooSoonException e) {
        return tooManyRequests(e.retryAfter(), e.getMessage());
    }

    @ExceptionHandler({ExportLinkNotFoundException.class, PlayerNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(AccountDeletionRefusedException.class)
    ProblemDetail handleDeletionRefused(AccountDeletionRefusedException e) {
        ProblemDetail problem = conflict(e.getMessage(), "GROUPS_TO_HAND_OVER");
        problem.setProperty("groups", e.groups());
        return problem;
    }

    @ExceptionHandler(MailException.class)
    ProblemDetail handleMail(MailException e) {
        log.error("Email code could not be sent: {}", LogMasking.describe(e));
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "The code could not be sent right now, ask for a new one in a moment");
    }

    @ExceptionHandler(TaskRejectedException.class)
    ProblemDetail handleMailQueueFull(TaskRejectedException e) {
        log.error("Email queue is full, the code was not queued");
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "The code could not be sent right now, ask for a new one in a moment");
    }

    @ExceptionHandler(IdentityProviderException.class)
    ProblemDetail handleProvider(IdentityProviderException e) {
        log.error("Identity provider error: {}", LogMasking.apply(e.getMessage()));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Identity provider is currently unavailable");
    }

    private static ProblemDetail conflict(String detail, String reason) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail);
        problem.setProperty("reason", reason);
        return problem;
    }

    private static ResponseEntity<ProblemDetail> tooManyRequests(Duration retryAfter, String detail) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, retryAfter.toSeconds())))
                .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, detail));
    }
}
