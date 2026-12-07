package com.fiply.friends.internal;

import com.fiply.shared.events.PlayerBlockedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("friendsPlayerBlockedListener")
@RequiredArgsConstructor
@Slf4j
class PlayerBlockedListener {

    private final FriendService friendService;

    @ApplicationModuleListener
    void onPlayerBlocked(PlayerBlockedEvent event) {
        int removed = friendService.separate(event.blockerId(), event.blockedId());
        log.info("Removed {} friendships and friend invitations after {} blocked {}", removed, event.blockerId(),
                event.blockedId());
    }
}
