package com.fiply.football.internal.sync;

public class SyncJobBusyException extends RuntimeException {

    public SyncJobBusyException(SyncJob job) {
        super("Sync job " + job.key() + " is already running");
    }
}
