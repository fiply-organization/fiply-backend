package com.typer.groups.internal;

import com.typer.shared.events.UserDeletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("groupsDeletedAccountListener")
@RequiredArgsConstructor
@Slf4j
class DeletedAccountListener {

    private final GroupCommandService groupCommandService;

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        groupCommandService.forgetMember(event.userId());
        log.info("Cleared group membership of deleted user {}", event.userId());
    }
}
