package com.typer.friends.internal.web;

import com.typer.friends.internal.FriendLinkNotFoundException;
import com.typer.friends.internal.InvalidFriendRequestException;
import com.typer.friends.internal.UnknownPlayerException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = FriendController.class)
class FriendExceptionHandler {

    @ExceptionHandler({UnknownPlayerException.class, FriendLinkNotFoundException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(InvalidFriendRequestException.class)
    ProblemDetail handleInvalid(InvalidFriendRequestException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
