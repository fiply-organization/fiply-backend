package com.typer.users.internal;

import java.time.OffsetDateTime;

public class LoginChangeTooSoonException extends RuntimeException {

    private final transient OffsetDateTime changeableFrom;

    public LoginChangeTooSoonException(OffsetDateTime changeableFrom) {
        super("The nickname was changed recently and can be changed again from " + changeableFrom);
        this.changeableFrom = changeableFrom;
    }

    public OffsetDateTime changeableFrom() {
        return changeableFrom;
    }
}
