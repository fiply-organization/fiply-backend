package com.typer.ranks.internal;

import com.typer.shared.events.UserDeletedEvent;
import com.typer.shared.events.UserPointsRecalculatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RankListener {

    private final RankService rankService;

    @ApplicationModuleListener
    void onPointsRecalculated(UserPointsRecalculatedEvent event) {
        rankService.recalculate(event.userId());
    }

    @ApplicationModuleListener
    void onUserDeleted(UserDeletedEvent event) {
        rankService.forget(event.userId());
    }
}
