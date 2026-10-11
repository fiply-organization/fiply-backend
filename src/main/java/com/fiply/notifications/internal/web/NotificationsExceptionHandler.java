package com.fiply.notifications.internal.web;

import com.fiply.notifications.internal.MissingDeviceTokenException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = DeviceController.class)
class NotificationsExceptionHandler {

    @ExceptionHandler(MissingDeviceTokenException.class)
    ProblemDetail handleMissingToken(MissingDeviceTokenException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
