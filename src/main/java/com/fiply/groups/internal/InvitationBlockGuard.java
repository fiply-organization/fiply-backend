package com.fiply.groups.internal;

import com.fiply.groups.internal.port.BlockListPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class InvitationBlockGuard {

    private final BlockListPort blockList;

    void requireNotBlocked(UUID me, UUID inviteeId) {
        if (!blockList.blockedEitherWay(me, inviteeId)) {
            return;
        }
        if (blockList.hasBlocked(me, inviteeId)) {
            throw new InvitationConflictException(InvitationConflictException.Reason.PLAYER_BLOCKED,
                    "Player " + inviteeId + " is blocked by you");
        }
        throw new UnknownPlayerException(inviteeId);
    }
}
