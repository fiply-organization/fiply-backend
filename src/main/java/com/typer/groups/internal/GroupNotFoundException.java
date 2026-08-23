package com.typer.groups.internal;

import java.util.UUID;

public class GroupNotFoundException extends RuntimeException {

    public GroupNotFoundException(UUID groupId) {
        super("No group " + groupId + " you belong to");
    }
}
