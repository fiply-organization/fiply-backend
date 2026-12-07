package com.fiply.groups.internal;

import com.fiply.shared.events.PlayerBlockedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("groupsPlayerBlockedListener")
@RequiredArgsConstructor
@Slf4j
class PlayerBlockedListener {

    private final GroupCommandService groupCommandService;

    @ApplicationModuleListener
    void onPlayerBlocked(PlayerBlockedEvent event) {
        int removed = groupCommandService.dropInvitationsBetween(event.blockerId(), event.blockedId());
        log.info("Removed {} group invitations after {} blocked {}", removed, event.blockerId(), event.blockedId());
    }
}
