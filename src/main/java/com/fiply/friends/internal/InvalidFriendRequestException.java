package com.fiply.friends.internal;

public class InvalidFriendRequestException extends RuntimeException {

    public InvalidFriendRequestException(String message) {
        super(message);
    }
}
