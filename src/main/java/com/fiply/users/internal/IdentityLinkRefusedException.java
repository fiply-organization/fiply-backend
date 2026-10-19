package com.fiply.users.internal;

public class IdentityLinkRefusedException extends RuntimeException {

    private final transient Reason reason;

    public IdentityLinkRefusedException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        BOTH_ACCOUNTS_IN_USE
    }
}
