package com.fiply.groups.internal.web;

import com.fiply.groups.internal.GroupLimitException;
import com.fiply.groups.internal.GroupLockedException;
import com.fiply.groups.internal.NicknameRequiredException;
import com.fiply.groups.internal.GroupNotFoundException;
import com.fiply.groups.internal.InvalidGroupException;
import com.fiply.groups.internal.InvalidInviteCodeException;
import com.fiply.groups.internal.NotGroupOwnerException;
import com.fiply.groups.internal.OwnerCannotLeaveException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {GroupController.class, AdminGroupController.class})
class GroupExceptionHandler {

    @ExceptionHandler({GroupNotFoundException.class, InvalidInviteCodeException.class})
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

    @ExceptionHandler(InvalidGroupException.class)
    ProblemDetail handleInvalid(InvalidGroupException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
