package com.fiply.groups.internal;

public class GroupLockedException extends RuntimeException {

    private final transient Reason reason;

    public GroupLockedException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    public enum Reason {
        MEMBER_REMOVAL_LOCKED,
        COMPETITION_IN_PLAY,
        SEASON_FINISHED
    }
}
