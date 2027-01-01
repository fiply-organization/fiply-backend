package com.fiply.achievements.internal.web;

import com.fiply.achievements.internal.PlayerNotVisibleException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {PlayerAchievementController.class, PlayerBadgeController.class})
class AchievementExceptionHandler {

    @ExceptionHandler(PlayerNotVisibleException.class)
    ProblemDetail handleNotVisible(PlayerNotVisibleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
}
