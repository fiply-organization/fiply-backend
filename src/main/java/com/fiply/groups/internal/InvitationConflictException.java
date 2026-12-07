package com.fiply.groups.internal;

public class InvitationConflictException extends RuntimeException {

    private final transient Reason reason;

    public InvitationConflictException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        ALREADY_MEMBER,
        ALREADY_INVITED,
        PLAYER_BLOCKED
    }
}
