package com.fiply.moderation.internal;

import java.util.UUID;

public class ReportNotFoundException extends RuntimeException {

    public ReportNotFoundException(UUID reportId) {
        super("Report " + reportId + " does not exist");
    }
}
