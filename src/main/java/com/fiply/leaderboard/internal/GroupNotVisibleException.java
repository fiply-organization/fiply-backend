package com.fiply.leaderboard.internal;

import java.util.UUID;

public class GroupNotVisibleException extends RuntimeException {

    public GroupNotVisibleException(UUID groupId) {
        super("No group " + groupId + " you belong to");
    }
}
