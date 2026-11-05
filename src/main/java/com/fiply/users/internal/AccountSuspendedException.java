package com.fiply.users.internal;

import java.util.UUID;

public class AccountSuspendedException extends RuntimeException {

    public AccountSuspendedException(UUID userId) {
        super("Account " + userId + " is suspended");
    }
}
