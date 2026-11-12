package com.fiply.groups.internal;

import java.util.UUID;

public class InvitationNotFoundException extends RuntimeException {

    public InvitationNotFoundException(UUID groupId) {
        super("No invitation to group " + groupId + " is waiting for you");
    }
}
