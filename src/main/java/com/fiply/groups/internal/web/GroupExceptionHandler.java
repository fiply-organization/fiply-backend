package com.fiply.groups.internal.web;

import com.fiply.groups.internal.GroupInviteLimitException;
import com.fiply.groups.internal.GroupLimitException;
import com.fiply.groups.internal.GroupLockedException;
import com.fiply.groups.internal.NicknameRequiredException;
import com.fiply.groups.internal.GroupNotFoundException;
import com.fiply.groups.internal.InvalidGroupException;
import com.fiply.groups.internal.InvalidInviteCodeException;
import com.fiply.groups.internal.InvitationConflictException;
import com.fiply.groups.internal.InvitationNotFoundException;
import com.fiply.groups.internal.NotGroupOwnerException;
import com.fiply.groups.internal.OwnerCannotLeaveException;
import com.fiply.groups.internal.TooManyWrongCodesException;
import com.fiply.groups.internal.UnknownPlayerException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {GroupController.class, AdminGroupController.class,
        GroupInvitationController.class})
class GroupExceptionHandler {

    @ExceptionHandler({GroupNotFoundException.class, InvalidInviteCodeException.class, UnknownPlayerException.class,
            InvitationNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(NotGroupOwnerException.class)
    ProblemDetail handleNotOwner(NotGroupOwnerException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(OwnerCannotLeaveException.class)
    ProblemDetail handleOwnerLeaving(OwnerCannotLeaveException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(NicknameRequiredException.class)
    ProblemDetail handleNicknameRequired(NicknameRequiredException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "NICKNAME_REQUIRED");
        return problem;
    }

    @ExceptionHandler(GroupLockedException.class)
    ProblemDetail handleLocked(GroupLockedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", e.reason().name());
        return problem;
    }

    @ExceptionHandler(GroupLimitException.class)
    ProblemDetail handleLimit(GroupLimitException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", e.reason().name());
        problem.setProperty("limit", e.limit());
        return problem;
    }

    @ExceptionHandler(InvitationConflictException.class)
    ProblemDetail handleInvitationConflict(InvitationConflictException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", e.reason().name());
        return problem;
    }

    @ExceptionHandler(GroupInviteLimitException.class)
    ResponseEntity<ProblemDetail> handleInviteLimit(GroupInviteLimitException e) {
        long retryAfter = Math.max(1, e.retryAfter().toSeconds());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        problem.setProperty("reason", "GROUP_INVITE_LIMIT_REACHED");
        problem.setProperty("limit", e.limit());
        problem.setProperty("retryAfterSeconds", retryAfter);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter))
                .body(problem);
    }

    @ExceptionHandler(TooManyWrongCodesException.class)
    ResponseEntity<ProblemDetail> handleTooManyWrongCodes(TooManyWrongCodesException e) {
        long retryAfter = Math.max(1, e.retryAfter().toSeconds());
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        problem.setProperty("reason", "TOO_MANY_WRONG_CODES");
        problem.setProperty("limit", e.limit());
        problem.setProperty("retryAfterSeconds", retryAfter);
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfter))
                .body(problem);
    }

    @ExceptionHandler(InvalidGroupException.class)
    ProblemDetail handleInvalid(InvalidGroupException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
