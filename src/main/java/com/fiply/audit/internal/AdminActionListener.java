package com.fiply.audit.internal;

import com.fiply.shared.events.AdminActionEvent;
import com.fiply.shared.events.UserDeletedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AdminActionListener {

    private final AdminActionLog actionLog;

    @ApplicationModuleListener
    void onAdminAction(AdminActionEvent event) {
        actionLog.record(event);
    }

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        actionLog.forgetDetailsOf(event.userId());
    }
}
