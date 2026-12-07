package com.fiply.blocks.internal;

import com.fiply.shared.events.UserDeletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("blocksDeletedAccountListener")
@RequiredArgsConstructor
@Slf4j
class DeletedAccountListener {

    private final BlockService blockService;

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        int removed = blockService.forget(event.userId());
        log.info("Cleared {} blocks set by or against deleted user {}", removed, event.userId());
    }
}
