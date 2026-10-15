package com.fiply.football.internal.web;

import com.fiply.football.internal.sync.SyncJob;

public class SyncJobTakesNoLimitsException extends RuntimeException {

    public SyncJobTakesNoLimitsException(SyncJob job) {
        super("Sync job " + job.key() + " is not a backfill and takes no batch or reserve");
    }
}
