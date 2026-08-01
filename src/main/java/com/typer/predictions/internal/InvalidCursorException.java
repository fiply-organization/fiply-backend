package com.typer.predictions.internal;

public class InvalidCursorException extends RuntimeException {

    public InvalidCursorException(String cursor) {
        super("Cursor \"" + cursor + "\" is not a cursor this endpoint issued");
    }
}
