package com.typer.friends.internal;

public class FriendLinkNotFoundException extends RuntimeException {

    public FriendLinkNotFoundException() {
        super("No player answers to that link");
    }
}
