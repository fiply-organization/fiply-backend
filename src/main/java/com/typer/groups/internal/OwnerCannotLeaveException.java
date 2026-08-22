package com.typer.groups.internal;

import java.util.UUID;

public class OwnerCannotLeaveException extends RuntimeException {

    public OwnerCannotLeaveException(UUID groupId) {
        super("Hand group " + groupId + " over to someone else or dissolve it before leaving");
    }
}
