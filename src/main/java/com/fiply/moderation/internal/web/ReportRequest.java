package com.fiply.moderation.internal.web;

import com.fiply.moderation.internal.ReportReason;
import jakarta.validation.constraints.NotNull;

record ReportRequest(@NotNull ReportReason reason) {
}
