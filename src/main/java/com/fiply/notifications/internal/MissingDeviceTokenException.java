package com.fiply.notifications.internal;

public class MissingDeviceTokenException extends RuntimeException {

    public MissingDeviceTokenException() {
        super("token is required");
    }
}
