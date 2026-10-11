package com.fiply.predictions.internal;

import java.util.UUID;

public class UserNotVisibleException extends RuntimeException {

    public UserNotVisibleException(UUID userId) {
        super("No player " + userId + " you share a group with");
    }
}
