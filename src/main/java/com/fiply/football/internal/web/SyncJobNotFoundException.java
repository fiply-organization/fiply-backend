package com.fiply.football.internal.web;

public class SyncJobNotFoundException extends RuntimeException {

    public SyncJobNotFoundException(String job) {
        super("Sync job " + job + " not found");
    }
}
