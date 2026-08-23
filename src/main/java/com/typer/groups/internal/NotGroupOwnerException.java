package com.typer.groups.internal;

import java.util.UUID;

public class NotGroupOwnerException extends RuntimeException {

    public NotGroupOwnerException(UUID groupId) {
        super("Only the owner may change group " + groupId);
    }
}
