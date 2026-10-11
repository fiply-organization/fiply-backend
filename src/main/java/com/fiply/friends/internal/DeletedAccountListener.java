package com.fiply.friends.internal;

import com.fiply.shared.events.UserDeletedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component("friendsDeletedAccountListener")
@RequiredArgsConstructor
@Slf4j
class DeletedAccountListener {

    private final FriendService friendService;

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        friendService.forget(event.userId());
        log.info("Cleared friendships of deleted user {}", event.userId());
    }
}
