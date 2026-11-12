package com.fiply.groups.internal;

public class GroupLimitException extends RuntimeException {

    private final transient Reason reason;
    private final int limit;

    public GroupLimitException(Reason reason, int limit, String message) {
        super(message);
        this.reason = reason;
        this.limit = limit;
    }

    public Reason reason() {
        return reason;
    }

    public int limit() {
        return limit;
    }

    public enum Reason {
        GROUP_FULL,
        COMPETITION_LIMIT_REACHED,
        GROUP_CREATION_LIMIT_REACHED,
        GROUP_LIMIT_REACHED,
        INVITEE_GROUP_LIMIT_REACHED
    }
}
