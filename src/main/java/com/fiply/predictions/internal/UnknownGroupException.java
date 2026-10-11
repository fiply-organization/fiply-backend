package com.fiply.predictions.internal;

import java.util.UUID;

public class UnknownGroupException extends RuntimeException {

    public UnknownGroupException(UUID groupId) {
        super("No such group you belong to: " + groupId);
    }
}
