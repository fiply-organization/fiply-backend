package com.fiply.petitions.internal.web;

import com.fiply.petitions.internal.InvalidSignatureException;
import com.fiply.petitions.internal.UnknownPetitionException;
import com.fiply.petitions.internal.UnknownSignatureLinkException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = PetitionController.class)
class PetitionExceptionHandler {

    @ExceptionHandler({UnknownPetitionException.class, UnknownSignatureLinkException.class})
    ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(InvalidSignatureException.class)
    ProblemDetail handleInvalid(InvalidSignatureException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(TaskRejectedException.class)
    ProblemDetail handleMailQueueFull(TaskRejectedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Try again in a moment");
    }
}
