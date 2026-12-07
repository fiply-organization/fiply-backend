package com.fiply.blocks.internal.web;

import com.fiply.blocks.internal.BlockLimitException;
import com.fiply.blocks.internal.SelfBlockException;
import com.fiply.blocks.internal.UnknownPlayerException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = BlockController.class)
class BlockExceptionHandler {

    @ExceptionHandler(UnknownPlayerException.class)
    ProblemDetail handleNotFound(UnknownPlayerException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(BlockLimitException.class)
    ProblemDetail handleLimit(BlockLimitException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        problem.setProperty("reason", "BLOCK_LIMIT_REACHED");
        problem.setProperty("limit", e.limit());
        return problem;
    }

    @ExceptionHandler(SelfBlockException.class)
    ProblemDetail handleSelfBlock(SelfBlockException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }
}
