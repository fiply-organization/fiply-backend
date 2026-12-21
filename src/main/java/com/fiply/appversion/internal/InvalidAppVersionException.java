package com.fiply.appversion.internal;

public class InvalidAppVersionException extends RuntimeException {

    InvalidAppVersionException(String message) {
        super(message);
    }
}
