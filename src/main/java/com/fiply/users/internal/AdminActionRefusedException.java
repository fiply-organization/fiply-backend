package com.fiply.users.internal;

public class AdminActionRefusedException extends RuntimeException {

    private final transient Reason reason;

    public AdminActionRefusedException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        OWN_ACCOUNT,
        ADMIN_ACCOUNT,
        ACCOUNT_DELETED,
        ACCOUNT_SUSPENDED,
        REVIEW_ACCOUNT,
        INVALID_CODE
    }
}
