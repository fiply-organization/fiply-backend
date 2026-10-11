package com.fiply.users.internal;

public class SignUpNotAbandonableException extends RuntimeException {

    private final transient Reason reason;

    public SignUpNotAbandonableException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        NICKNAME_CHOSEN,
        ACCOUNT_IN_USE
    }
}
