package com.fiply.blocks.internal;

public class BlockLimitException extends RuntimeException {

    private final int limit;

    public BlockLimitException(int limit) {
        super("A player may block at most " + limit + " players");
        this.limit = limit;
    }

    public int limit() {
        return limit;
    }
}
