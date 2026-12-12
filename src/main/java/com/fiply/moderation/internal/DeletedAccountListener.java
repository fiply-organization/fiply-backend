package com.fiply.moderation.internal;

import com.fiply.shared.events.UserDeletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("moderationDeletedAccountListener")
@RequiredArgsConstructor
@Slf4j
class DeletedAccountListener {

    private final ReportService reportService;
    private final WarningService warningService;

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        int removed = reportService.forget(event.userId());
        int warnings = warningService.forget(event.userId());
        log.info("Cleared {} reports made by or about and {} warnings of deleted user {}", removed, warnings,
                event.userId());
    }
}
