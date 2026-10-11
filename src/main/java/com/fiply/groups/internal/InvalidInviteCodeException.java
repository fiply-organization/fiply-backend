package com.fiply.groups.internal;

public class InvalidInviteCodeException extends RuntimeException {

    public InvalidInviteCodeException(String code) {
        super("No group answers to that invite code");
    }
}
