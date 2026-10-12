package com.fiply.moderation.internal;

public class SelfReportException extends RuntimeException {

    public SelfReportException() {
        super("A player cannot report themselves");
    }
}
