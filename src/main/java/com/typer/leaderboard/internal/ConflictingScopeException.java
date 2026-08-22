package com.typer.leaderboard.internal;

public class ConflictingScopeException extends RuntimeException {

    public ConflictingScopeException() {
        super("Ask for one standing at a time: either a group or the friends scope");
    }
}
