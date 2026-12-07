package com.fiply.friends.internal.web;

import com.fiply.friends.internal.AlreadyFriendsException;
import com.fiply.friends.internal.AlreadyInvitedException;
import com.fiply.friends.internal.FriendInviteLimitException;
import com.fiply.friends.internal.FriendLinkNotFoundException;
import com.fiply.friends.internal.InvalidFriendRequestException;
import com.fiply.friends.internal.NicknameRequiredException;
import com.fiply.friends.internal.PlayerBlockedException;
import com.fiply.friends.internal.UnknownLoginException;
import com.fiply.friends.internal.UnknownPlayerException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = FriendController.class)
class FriendExceptionHandler {

    @ExceptionHandler({UnknownPlayerException.class, FriendLinkNotFoundException.class, UnknownLoginException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(NicknameRequiredException.class)
    ProblemDetail handleNicknameRequired(NicknameRequiredException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "NICKNAME_REQUIRED");
        return problem;
    }

    @ExceptionHandler(AlreadyFriendsException.class)
    ProblemDetail handleAlreadyFriends(AlreadyFriendsException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "ALREADY_FRIENDS");
        return problem;
    }

    @ExceptionHandler(AlreadyInvitedException.class)
    ProblemDetail handleAlreadyInvited(AlreadyInvitedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "ALREADY_INVITED");
        return problem;
    }

    @ExceptionHandler(PlayerBlockedException.class)
    ProblemDetail handlePlayerBlocked(PlayerBlockedException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "PLAYER_BLOCKED");
        return problem;
    }

    @ExceptionHandler(FriendInviteLimitException.class)
    ResponseEntity<ProblemDetail> handleInviteLimit(FriendInviteLimitException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        problem.setProperty("reason", "FRIEND_INVITE_LIMIT_REACHED");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, e.retryAfter().toSeconds())))
                .body(problem);
    }

    @ExceptionHandler(InvalidFriendRequestException.class)
    ProblemDetail handleInvalid(InvalidFriendRequestException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
