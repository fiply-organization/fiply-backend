package com.typer.users.internal;

public class EmailChangeRefusedException extends RuntimeException {

    private final transient Reason reason;

    public EmailChangeRefusedException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        CURRENT_EMAIL_NOT_CONFIRMED,
        PROVIDER_OWNS_EMAIL
    }
}
