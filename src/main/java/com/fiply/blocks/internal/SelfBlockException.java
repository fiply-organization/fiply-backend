package com.fiply.blocks.internal;

public class SelfBlockException extends RuntimeException {

    public SelfBlockException() {
        super("A player cannot block themselves");
    }
}
